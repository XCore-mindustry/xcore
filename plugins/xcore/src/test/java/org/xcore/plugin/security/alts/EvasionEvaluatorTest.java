package org.xcore.plugin.security.alts;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.AltsConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.metrics.MetricsService;
import org.xcore.plugin.model.AuditAppendResult;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.security.alts.AltLink.Kind;
import org.xcore.plugin.security.alts.EvasionPolicy.Action;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.moderation.AuditService;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EvasionEvaluatorTest {
    static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

    AltsSettings settings = mock(AltsSettings.class);
    IdentityKeys keys = IdentityKeysTest.keys("0123456789abcdef-secret");
    ConnectionRepository connections = mock(ConnectionRepository.class);
    AltsStore store = mock(AltsStore.class);
    AltLookupService lookup = mock(AltLookupService.class);
    PlayerDataRepository players = mock(PlayerDataRepository.class);
    AuditService audit = mock(AuditService.class);
    NetworkService network = mock(NetworkService.class);
    MetricsService metrics = mock(MetricsService.class);
    AltsConfig config = new AltsConfig();
    EvasionEvaluator evaluator;
    BanData root;

    @BeforeEach
    void setUp() {
        config.mode = "enforce";
        when(settings.config()).thenReturn(config);
        when(settings.enforceAllowed()).thenReturn(true);
        when(settings.server()).thenReturn("mini-pvp");
        when(audit.append(any())).thenReturn(AuditAppendResult.failure("test"));
        root = BanData.builder().uuid("banned").name("Old").build();
        root.banId = 41;
        evaluator = new EvasionEvaluator(settings, keys, connections, store, lookup, players, audit, network, metrics);
    }

    Sighting join() {
        return new Sighting("new", "usid", "203.0.113.7", "Fresh", "mini-pvp", NOW, Sighting.Via.JOIN, Set.of());
    }

    void linkedBy(Set<Kind> kinds) {
        var link = new AltLink("banned", AltLinks.strength(kinds), kinds, List.of("mini-pvp"), 0, Instant.EPOCH,
                NOW, NOW, List.of("mini-pvp"));
        when(lookup.graph(eq("new"), any(), eq(NOW)))
                .thenReturn(new AltLookupService.Graph("new", List.of(), List.of(link), 0, false));
        when(lookup.activeBans(any())).thenReturn(Map.of("banned", root));
        when(store.denyFlagsOf("new")).thenReturn(List.of(new AltsStore.Flag("new", 41, "banned", "device",
                Action.DENY, NOW, NOW, 1)));
    }

    @Test
    void newAccountOnABannedDeviceIsDeniedAndReported() {
        linkedBy(Set.of(Kind.DEVICE));
        when(store.saveFlag(eq("new"), any(), eq("mini-pvp"), eq(NOW))).thenReturn(true);

        var outcome = evaluator.onJoin(join());

        assertThat(outcome.denyBy()).isSameAs(root);
        assertThat(outcome.notices()).singleElement().satisfies(notice -> {
            assertThat(notice.banId()).isEqualTo(41);
            assertThat(notice.action()).isEqualTo(Action.DENY);
            assertThat(notice.bannedName()).isEqualTo("Old");
        });
        verify(connections).record(eq(join()), any());
        verify(audit).append(any());
    }

    @Test
    void aKnownFlagIsNotAnnouncedAgainButStillDenies() {
        linkedBy(Set.of(Kind.DEVICE));
        when(store.saveFlag(eq("new"), any(), anyString(), any())).thenReturn(false);

        var outcome = evaluator.onJoin(join());

        assertThat(outcome.denyBy()).isSameAs(root);
        assertThat(outcome.notices()).isEmpty();
        verify(audit, never()).append(any());
    }

    @Test
    void aPairDismissedDuringTheJoinIsNotKicked() {
        linkedBy(Set.of(Kind.DEVICE));
        when(store.saveFlag(eq("new"), any(), anyString(), any())).thenReturn(false);
        when(store.denyFlagsOf("new")).thenReturn(List.of());

        var outcome = evaluator.onJoin(join());

        assertThat(outcome.denyBy()).isNull();
    }

    @Test
    void olderAccountIsOnlyReported() {
        linkedBy(Set.of(Kind.DEVICE));
        var data = new PlayerData();
        data.uuid = "new";
        data.totalPlayTime = 600;
        when(players.findByUuid("new")).thenReturn(data);
        when(store.saveFlag(eq("new"), any(), anyString(), any())).thenReturn(true);

        var outcome = evaluator.onJoin(join());

        assertThat(outcome.denyBy()).isNull();
        assertThat(outcome.notices()).singleElement().extracting(EvasionEvaluator.Notice::action).isEqualTo(Action.NOTIFY);
    }

    @Test
    void noBannedLinkDoesNothing() {
        when(lookup.graph(eq("new"), any(), eq(NOW)))
                .thenReturn(new AltLookupService.Graph("new", List.of(), List.of(), 0, false));

        assertThat(evaluator.onJoin(join())).isSameAs(EvasionEvaluator.Outcome.NONE);
        verify(store, never()).saveFlag(anyString(), any(), anyString(), any());
    }
}
