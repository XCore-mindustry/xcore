package org.xcore.plugin.social.presence;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PlayerPresenceRepository;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerPresenceChangedV1;
import org.xcore.protocol.generated.messages.identity.PlayerPresenceChangedV1State;

import java.util.List;
import java.util.Map;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PresenceServiceTest {

    private final PresenceStore store = mock(PresenceStore.class);
    private final PlayerPresenceRepository flags = mock(PlayerPresenceRepository.class);
    private final NetworkService network = mock(NetworkService.class);
    private PresenceService presence;

    @BeforeEach
    void setUp() {
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = "hub";
        presence = new PresenceService(store, flags, mock(SessionService.class), network, config);
        when(flags.markOnlineAsync(anyString(), anyString())).thenReturn(completedFuture(true));
        when(flags.markOfflineAsync(anyString(), anyString())).thenReturn(completedFuture(true));
    }

    @Test
    void aPlayerWhoComesOnlineIsAnnounced() {
        presence.announce(at(Visibility.SERVER), "Ann", null);
        verify(network).post(new PlayerPresenceChangedV1("uuid-ann", 7, "Ann", "hub",
                PlayerPresenceChangedV1State.ONLINE, null, true));
    }

    @Test
    void aPlayerWhoMovesIsAnnouncedWithWhereTheyCameFrom() {
        presence.announce(at(Visibility.ONLINE), "Ann", "pvp");
        verify(network).post(new PlayerPresenceChangedV1("uuid-ann", 7, "Ann", "hub",
                PlayerPresenceChangedV1State.MOVED, "pvp", false));
    }

    @Test
    void aQuickReconnectAndHiddenPlayersAreNotAnnounced() {
        presence.announce(at(Visibility.SERVER), "Ann", "hub");
        presence.announce(at(Visibility.HIDDEN), "Ann", null);
        presence.announce(new Presence("uuid-new", -1, "hub", 1L, Visibility.SERVER), "New", null);
        verify(network, never()).post(any());
    }

    @Test
    void joiningMarksThePlayerOnlineAndClaimsPresence() {
        PlayerData data = PlayerData.builder().uuid("uuid-ann").pid(7).nickname("Ann").build();
        Session session = mock(Session.class);
        session.data = data;
        when(store.claim(any())).thenReturn(completedFuture("hub"));

        presence.joined(session);

        assertThat(data.online).isTrue();
        assertThat(data.onlineServer).isEqualTo("hub");
        verify(flags).markOnlineAsync("uuid-ann", "hub");
        verify(network, never()).post(any());

        presence.left(data);
        assertThat(data.online).isFalse();
        verify(flags).markOfflineAsync("uuid-ann", "hub");
        verify(store).release("uuid-ann", "hub");
    }

    @Test
    void findLeavesOutHiddenPlayers() {
        when(store.find(anyCollection())).thenReturn(completedFuture(Map.of(
                "uuid-ann", at(Visibility.SERVER),
                "uuid-bob", new Presence("uuid-bob", 8, "pvp", 1L, Visibility.HIDDEN))));
        assertThat(presence.find(List.of("uuid-ann", "uuid-bob")).toCompletableFuture().join())
                .containsOnlyKeys("uuid-ann");
    }

    @Test
    void anEmptyServerReadsAsOffline() {
        assertThat(RedisPresenceStore.parse("u", Map.of("server", "", "pid", "3"))).isNull();
        assertThat(RedisPresenceStore.parse("u", null)).isNull();
        assertThat(RedisPresenceStore.parse("u", Map.of("server", "pvp", "pid", "3", "since", "5", "vis", "online")))
                .isEqualTo(new Presence("u", 3, "pvp", 5L, Visibility.ONLINE));
    }

    private static Presence at(Visibility visibility) {
        return new Presence("uuid-ann", 7, "hub", 1L, visibility);
    }
}
