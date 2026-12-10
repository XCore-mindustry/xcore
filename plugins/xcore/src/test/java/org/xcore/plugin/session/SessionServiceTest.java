package org.xcore.plugin.session;

import mindustry.game.Team;
import mindustry.gen.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.service.TopMenuCacheService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static com.ospx.flubundle.Bundle.args;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SessionServiceTest {

    @Test
    void asyncLookupFallsBackToUsernameWhenPidIsMissing() {
        var repository = mock(PlayerDataRepository.class);
        var missingPid = new CompletableFuture<PlayerData>();
        var player = new PlayerData("uuid-player", true);
        when(repository.findByPidAsync(123)).thenReturn(missingPid);
        when(repository.findByUsernameAsync("123")).thenReturn(CompletableFuture.completedFuture(player));
        var service = SessionServiceFixture.with(repository);

        var result = service.resolvePlayerDataAsync("123").toCompletableFuture();

        assertThat(result).isNotDone();
        verify(repository, never()).findByUsernameAsync("123");
        missingPid.complete(null);
        assertThat(result).isCompletedWithValue(player);
    }

    @Test
    void asyncLookupUsesTheUuidCacheValueCapturedBeforeStorage() {
        var repository = mock(PlayerDataRepository.class);
        var usernameLookup = new CompletableFuture<PlayerData>();
        when(repository.findByUsernameAsync("uuid-player")).thenReturn(usernameLookup);
        var service = SessionServiceFixture.with(repository);
        var original = session("uuid-player", Team.sharded);
        service.update(original);

        var result = service.resolvePlayerDataAsync("uuid-player").toCompletableFuture();
        service.update(session("uuid-player", Team.crux));
        usernameLookup.complete(null);

        assertThat(result).isCompletedWithValue(original.data);
        verify(repository, never()).findByUuidAsync("uuid-player");
    }

    @Test
    @DisplayName("incrementPlayTimeAsync invalidates top cache after persistence")
    void incrementPlayTimeAsync_invalidatesTopCacheAfterPersistence() throws Exception {
        PlayerDataRepository playerDataRepository = mock(PlayerDataRepository.class);
        TopMenuCacheService topMenuCacheService = mock(TopMenuCacheService.class);
        when(playerDataRepository.incrementPlayTimeAsync("uuid-1", 5))
                .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(true));

        var fixture = new SessionServiceFixture();
        fixture.players = playerDataRepository;
        fixture.topMenuCache = topMenuCacheService;
        SessionService service = fixture.build();

        Session session = mock(Session.class);
        session.data = new PlayerData("uuid-1", true);

        boolean result = service.incrementPlayTimeAsync(session, 5).toCompletableFuture().get();

        assertThat(result).isTrue();
        assertThat(session.data.totalPlayTime).isEqualTo(5);
        verify(topMenuCacheService).invalidateAllAsync();
    }

    @Test
    @DisplayName("incrementPlayTimeAsync does not apply delta on failed persistence")
    void incrementPlayTimeAsync_doesNotApplyDeltaOnFailedPersistence() throws Exception {
        PlayerDataRepository playerDataRepository = mock(PlayerDataRepository.class);
        when(playerDataRepository.incrementPlayTimeAsync("uuid-1", 5))
                .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(false));

        SessionService service = SessionServiceFixture.with(playerDataRepository);

        Session session = mock(Session.class);
        session.data = new PlayerData("uuid-1", true);

        boolean result = service.incrementPlayTimeAsync(session, 5).toCompletableFuture().get();

        assertThat(result).isFalse();
        assertThat(session.data.totalPlayTime).isZero();
    }

    @Test
    @DisplayName("getActive returns session only when fully active")
    void getActive_returnsSessionOnlyWhenFullyActive() {
        SessionService service = new SessionServiceFixture().build();

        assertThat(service.getActive("missing")).isNull();
        assertThat(service.getActive((mindustry.gen.Player) null)).isNull();

        mindustry.gen.Player player = mock(mindustry.gen.Player.class);
        when(player.uuid()).thenReturn("uuid-1");

        Session session = mock(Session.class);
        session.data = new PlayerData("uuid-1", true);
        service.update(session);
        assertThat(service.getActive("uuid-1")).isSameAs(session);
        assertThat(service.getActive(player)).isSameAs(session);

        // When data becomes null, getActive returns null
        session.data = null;
        assertThat(service.getActive("uuid-1")).isNull();
        assertThat(service.getActive(player)).isNull();
    }

    @Test
    @DisplayName("update with null or invalid session does not throw")
    void update_withInvalidData_doesNotThrow() {
        SessionService service = new SessionServiceFixture().build();

        org.assertj.core.api.Assertions.assertThatCode(() -> service.update((Session) null))
                .doesNotThrowAnyException();

        Session empty = mock(Session.class);
        empty.data = null;
        org.assertj.core.api.Assertions.assertThatCode(() -> service.update(empty))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("streamCached returns cached sessions")
    void streamCached_returnsCachedSessions() {
        SessionService service = new SessionServiceFixture().build();
        Session alpha = session("uuid-1", Team.sharded);
        Session beta = session("uuid-2", Team.crux);

        service.update(alpha);
        service.update(beta);

        List<Session> sessions = service.streamCached().toList();

        assertThat(sessions).containsExactlyInAnyOrder(alpha, beta);
    }

    @Test
    @DisplayName("getAllCachedSnapshot returns stable snapshot independent of later cache changes")
    void getAllCachedSnapshot_returnsStableSnapshotIndependentOfLaterCacheChanges() {
        SessionService service = new SessionServiceFixture().build();
        Session alpha = session("uuid-1", Team.sharded);
        Session beta = session("uuid-2", Team.crux);

        service.update(alpha);

        List<Session> snapshot = service.getAllCachedSnapshot();

        service.update(beta);

        assertThat(snapshot).containsExactly(alpha);
        assertThat(service.getAllCachedSnapshot()).containsExactlyInAnyOrder(alpha, beta);
    }

    @Test
    @DisplayName("getAllCached exposes snapshot semantics for enhanced for iteration")
    void getAllCached_exposesSnapshotSemanticsForEnhancedForIteration() {
        SessionService service = new SessionServiceFixture().build();
        Session alpha = session("uuid-1", Team.sharded);
        Session beta = session("uuid-2", Team.crux);

        service.update(alpha);

        ArrayList<String> visited = new ArrayList<>();

        for (Session session : service.getAllCached()) {
            visited.add(session.data.uuid);
            service.update(beta);
        }

        assertThat(visited).containsExactly("uuid-1");
        assertThat(service.getAllCachedSnapshot()).containsExactlyInAnyOrder(alpha, beta);
    }

    @Test
    @DisplayName("findByTeam returns only matching online sessions")
    void findByTeam_returnsOnlyMatchingOnlineSessions() {
        SessionService service = new SessionServiceFixture().build();
        Session red = session("uuid-red", Team.sharded);
        Session blue = session("uuid-blue", Team.crux);
        Session offline = sessionWithoutPlayer("uuid-offline");

        service.update(red);
        service.update(blue);
        service.update(offline);

        List<Session> sessions = service.findByTeam(Team.sharded);

        assertThat(sessions).containsExactly(red);
    }

    @Test
    @DisplayName("forEachOnline visits only sessions with online player data")
    void forEachOnline_visitsOnlySessionsWithOnlinePlayerData() {
        SessionService service = new SessionServiceFixture().build();
        Session red = session("uuid-red", Team.sharded);
        Session offline = sessionWithoutPlayer("uuid-offline");

        service.update(red);
        service.update(offline);

        ArrayList<String> visited = new ArrayList<>();

        service.forEachOnline(session -> visited.add(session.data.uuid));

        assertThat(visited).containsExactly("uuid-red");
    }

    @Test
    @DisplayName("broadcastToTeam sends only to matching team sessions")
    void broadcastToTeam_sendsOnlyToMatchingTeamSessions() {
        SessionService service = new SessionServiceFixture().build();
        Session red = session("uuid-red", Team.sharded);
        Session blue = session("uuid-blue", Team.crux);

        service.update(red);
        service.update(blue);

        service.broadcastToTeam(Team.sharded, "team-key", args("value", 1));

        verify(red.locale()).send("team-key", args("value", 1));
        verify(blue.locale(), never()).send("team-key", args("value", 1));
    }

    @Test
    @DisplayName("broadcastFiltered sends only to sessions matching predicate")
    void broadcastFiltered_sendsOnlyToSessionsMatchingPredicate() {
        SessionService service = new SessionServiceFixture().build();
        Session globalOn = session("uuid-on", Team.sharded);
        globalOn.data.globalChatVisible = true;
        Session globalOff = session("uuid-off", Team.crux);
        globalOff.data.globalChatVisible = false;

        service.update(globalOn);
        service.update(globalOff);

        service.broadcastFiltered("global-chat-format", args("message", "hello"), session -> session.data.globalChatVisible);

        verify(globalOn.locale()).send("global-chat-format", args("message", "hello"));
        verify(globalOff.locale(), never()).send("global-chat-format", args("message", "hello"));
    }

    @Test
    @DisplayName("broadcastFiltered can treat legacy null chat preference as enabled")
    void broadcastFiltered_treatsLegacyNullChatPreferenceAsEnabled() {
        SessionService service = new SessionServiceFixture().build();
        Session legacy = session("uuid-legacy", Team.sharded);
        legacy.data.globalChatVisible = null;
        Session disabled = session("uuid-disabled", Team.crux);
        disabled.data.globalChatVisible = false;

        service.update(legacy);
        service.update(disabled);

        service.broadcastFiltered("global-chat-format", args("message", "hello"), session -> !Boolean.FALSE.equals(session.data.globalChatVisible));

        verify(legacy.locale()).send("global-chat-format", args("message", "hello"));
        verify(disabled.locale(), never()).send("global-chat-format", args("message", "hello"));
    }

    @Test
    @DisplayName("findOnlineByPid returns matching online session, including negative pids, and null when offline or unassigned")
    void findOnlineByPid_returnsMatchingOnlineSessionAndNullWhenOfflineOrUnassigned() {
        SessionService service = new SessionServiceFixture().build();

        Session online = session("uuid-42", Team.sharded);
        online.data.pid = 42;
        service.update(online);
        Session eventPlayer = session("uuid-event", Team.sharded);
        eventPlayer.data.pid = -5;
        service.update(eventPlayer);

        assertThat(service.findOnlineByPid(42)).isSameAs(online);
        assertThat(service.findOnlineByPid(-5)).isSameAs(eventPlayer);
        assertThat(service.findOnlineByPid(999)).isNull();
        assertThat(service.findOnlineByPid(-1)).isNull();
        assertThat(service.findOnlineByPid(PlayerPids.NONE)).isNull();
    }

    @Test
    @DisplayName("getOrLoadFromDbAsync resolves from cache first and falls back to async repository")
    void getOrLoadFromDbAsync_resolvesFromCacheFirstAndFallsBackToRepository() throws Exception {
        PlayerDataRepository repository = mock(PlayerDataRepository.class);
        PlayerData offlineUuidPlayer = new PlayerData("uuid-offline", true);
        PlayerData offlinePidPlayer = new PlayerData("uuid-offline-pid", true);
        offlinePidPlayer.pid = 77;

        when(repository.findByUuidAsync("uuid-offline"))
                .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(offlineUuidPlayer));
        when(repository.findByPidAsync(77))
                .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(offlinePidPlayer));

        SessionService service = SessionServiceFixture.with(repository);

        Session online = session("uuid-online", Team.sharded);
        online.data.pid = 10;
        service.update(online);

        // Cached online lookups
        assertThat(service.getOrLoadFromDbAsync("uuid-online").toCompletableFuture().get())
                .isSameAs(online.data);
        assertThat(service.getOrLoadFromDbAsync(10).toCompletableFuture().get())
                .isSameAs(online.data);
        verify(repository, never()).findByUuidAsync("uuid-online");
        verify(repository, never()).findByPidAsync(10);

        // Offline lookups
        assertThat(service.getOrLoadFromDbAsync("uuid-offline").toCompletableFuture().get())
                .isSameAs(offlineUuidPlayer);
        assertThat(service.getOrLoadFromDbAsync(77).toCompletableFuture().get())
                .isSameAs(offlinePidPlayer);
        verify(repository).findByUuidAsync("uuid-offline");
        verify(repository).findByPidAsync(77);

        // Invalid inputs
        assertThat(service.getOrLoadFromDbAsync((String) null).toCompletableFuture().get()).isNull();
        assertThat(service.getOrLoadFromDbAsync("   ").toCompletableFuture().get()).isNull();
        assertThat(service.getOrLoadFromDbAsync(PlayerPids.NONE).toCompletableFuture().get()).isNull();
    }

    private Session session(String uuid, Team team) {
        Session session = mock(Session.class);
        Player player = mock(Player.class);
        Localization localization = mock(Localization.class);

        session.data = new PlayerData(uuid, true);
        session.player = player;
        session.localization = localization;

        when(player.team()).thenReturn(team);
        when(session.locale()).thenReturn(localization);
        return session;
    }

    private Session sessionWithoutPlayer(String uuid) {
        Session session = mock(Session.class);
        session.data = new PlayerData(uuid, true);
        return session;
    }
}
