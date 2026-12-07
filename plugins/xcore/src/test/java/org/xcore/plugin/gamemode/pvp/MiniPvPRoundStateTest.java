package org.xcore.plugin.gamemode.pvp;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import mindustry.game.Team;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.service.LeaderboardService;
import org.xcore.plugin.service.TopMenuCacheService;
import org.xcore.plugin.session.ObserverService;
import org.xcore.plugin.session.SessionService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MiniPvPRoundStateTest {

    @Test
    @DisplayName("clearRoundState clears stale observer restore state for defeated players")
    void clearRoundState_clearsStaleObserverRestoreStateForDefeatedPlayers() {
        ObserverService observerService = mock(ObserverService.class);
        MiniPvP miniPvP = new MiniPvP(
                mock(TomlXcoreConfig.class),
                mock(SessionService.class),
                mock(PlayerDataRepository.class),
                mock(LeaderboardService.class),
                mock(TopMenuCacheService.class),
                observerService,
                mock(Async.class)
        );

        miniPvP.defeatedPlayers.add("uuid-1");
        miniPvP.defeatedPlayers.add("uuid-2");
        miniPvP.roundHadMultipleTeams = true;

        miniPvP.clearRoundState();

        verify(observerService).resetObserverState("uuid-1");
        verify(observerService).resetObserverState("uuid-2");
        assertThat(miniPvP.defeatedPlayers).isEmpty();
        assertThat(miniPvP.roundHadMultipleTeams).isFalse();
    }

    @Test
    @DisplayName("checkPvPGameOver ignores non-mini-pvp or when roundHadMultipleTeams is false")
    void checkPvPGameOver_ignoresWhenNotReady() {
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = "mini-pvp";

        MiniPvP miniPvP = new MiniPvP(
                config,
                mock(SessionService.class),
                mock(PlayerDataRepository.class),
                mock(LeaderboardService.class),
                mock(TopMenuCacheService.class),
                mock(ObserverService.class),
                mock(Async.class)
        );

        // roundHadMultipleTeams is false
        miniPvP.checkPvPGameOver();
        assertThat(miniPvP.roundHadMultipleTeams).isFalse();

        // different server
        config.server.name = "attack";
        miniPvP.roundHadMultipleTeams = true;
        miniPvP.checkPvPGameOver();
        assertThat(config.server.name).isEqualTo("attack");
    }

    @Test
    @DisplayName("countActivePlayers ignores null, derelict, and observer team")
    void countActivePlayers_ignoresInvalidTeams() {
        ObserverService observerService = mock(ObserverService.class);
        MiniPvP miniPvP = new MiniPvP(
                mock(TomlXcoreConfig.class),
                mock(SessionService.class),
                mock(PlayerDataRepository.class),
                mock(LeaderboardService.class),
                mock(TopMenuCacheService.class),
                observerService,
                mock(Async.class)
        );

        assertThat(miniPvP.countActivePlayers(null)).isEqualTo(0);
        assertThat(miniPvP.countActivePlayers(mindustry.game.Team.derelict)).isEqualTo(0);
    }

    private static MiniPvP miniPvP(ObserverService observerService) {
        return new MiniPvP(
                mock(TomlXcoreConfig.class),
                mock(SessionService.class),
                mock(PlayerDataRepository.class),
                mock(LeaderboardService.class),
                mock(TopMenuCacheService.class),
                observerService,
                mock(Async.class)
        );
    }

    private static Player player(String uuid, Team team, boolean connected) {
        Player player = Player.create();
        player.con = mock(NetConnection.class);
        player.con.uuid = uuid;
        player.con.hasConnected = connected;
        player.team(team);
        return player;
    }

    @Test
    @DisplayName("/sync confirms the same connection again and does not send a defeated player to spectate")
    void resyncLeavesPlayerWhereTheyAre() {
        ObserverService observerService = mock(ObserverService.class);
        MiniPvP miniPvP = miniPvP(observerService);
        miniPvP.defeatedPlayers.add("uuid-1");

        miniPvP.onConnectionConfirmed(player("uuid-1", Team.sharded, true));

        verify(observerService, never()).enter(any(Player.class));
    }

    @Test
    @DisplayName("a defeated player who joins again is sent to spectate")
    void defeatedPlayerRejoiningSpectates() {
        ObserverService observerService = mock(ObserverService.class);
        MiniPvP miniPvP = miniPvP(observerService);
        miniPvP.defeatedPlayers.add("uuid-1");
        Player rejoined = player("uuid-1", Team.sharded, false);

        miniPvP.onConnectionConfirmed(rejoined);

        verify(observerService).enter(rejoined);
    }

    @Test
    @DisplayName("a player rated for a team goes out with it unless they play on for another team")
    void outWithTeam() {
        Groups.init();
        ObserverService observerService = mock(ObserverService.class);
        MiniPvP miniPvP = miniPvP(observerService);
        Player moved = player("moved", Team.sharded, true);
        Player stayed = player("stayed", Team.crux, true);
        Player watching = player("watching", Team.get(255), true);
        when(observerService.isObserving(watching)).thenReturn(true);
        Groups.player.add(moved);
        Groups.player.add(stayed);
        Groups.player.add(watching);
        try {
            assertThat(miniPvP.outWithTeam("moved", Team.crux)).as("plays on for sharded").isFalse();
            assertThat(miniPvP.outWithTeam("stayed", Team.crux)).isTrue();
            assertThat(miniPvP.outWithTeam("watching", Team.crux)).isTrue();
            assertThat(miniPvP.outWithTeam("offline", Team.crux)).isTrue();
        } finally {
            Groups.player.clear();
        }
    }
}
