package org.xcore.plugin.security.alts;

import com.ospx.flubundle.Bundle;
import mindustry.entities.EntityGroup;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.AltsConfig;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.permission.PermissionService;
import org.xcore.plugin.session.SessionService;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static com.ospx.flubundle.Bundle.args;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ConnectionRecorderTest {
    private final AltsSettings settings = mock(AltsSettings.class);
    private final SessionService sessions = mock(SessionService.class);
    private final AltsConfig config = new AltsConfig();
    private final OnlineLinks onlineLinks = mock(OnlineLinks.class);
    private final ConnectionRecorder recorder = new ConnectionRecorder(settings,
            mock(EvasionEvaluator.class), mock(ConnectionRepository.class), mock(AltsStore.class),
            mock(BanDataRepository.class), sessions, mock(PermissionService.class), mock(Bundle.class),
            mock(TomlSecretsConfig.class), mock(Async.class), onlineLinks);
    private EntityGroup<Player> originalPlayers;

    @BeforeEach
    void setUp() {
        originalPlayers = Groups.player;
        Groups.player = new EntityGroup<>(Player.class, false, false);
    }

    @AfterEach
    void tearDown() {
        Groups.player = originalPlayers;
    }

    private void joinFromANewDevice() {
        when(settings.config()).thenReturn(config);
        var sighting = new Sighting("one", "usid", "203.0.113.7", "Ann", "pvp", Instant.EPOCH, Sighting.Via.JOIN, Set.of());
        recorder.act(sighting, mock(NetConnection.class),
                new EvasionEvaluator.Outcome(List.of(), null, new EvasionEvaluator.NewDevice("Ann", 7), OnlineLinks.Links.NONE));
    }

    @Test
    void staffAreToldOfANewDevice() {
        config.mode = "notify";
        joinFromANewDevice();
        verify(sessions).broadcastFiltered(eq("alts-new-device"), eq(args("name", "Ann", "pid", 7)), any());
    }

    @Test
    void watchModeTellsNobodyOfANewDevice() {
        config.mode = "watch";
        joinFromANewDevice();
        verifyNoInteractions(sessions);
    }

    @Test
    void linksAreKeptOnlyWhileTheCheckedConnectionIsOnline() {
        when(settings.config()).thenReturn(config);
        var sighting = new Sighting("one", "usid", "203.0.113.7", "Ann", "pvp", Instant.EPOCH, Sighting.Via.JOIN, Set.of());
        var links = new OnlineLinks.Links(Set.of("two"), Set.of(), List.of());
        var outcome = new EvasionEvaluator.Outcome(List.of(), null, null, links);
        var player = mock(Player.class);
        when(player.uuid()).thenReturn("one");
        player.con = mock(NetConnection.class);

        recorder.act(sighting, player.con, outcome);
        verify(onlineLinks, never()).remember(any(), any());

        Groups.player.add(player);
        recorder.act(sighting, player.con, outcome);
        verify(onlineLinks).remember("one", links);
    }
}
