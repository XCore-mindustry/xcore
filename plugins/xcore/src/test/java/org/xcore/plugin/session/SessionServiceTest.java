package org.xcore.plugin.session;

import mindustry.game.Team;
import mindustry.gen.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.TopMenuCacheService;

import java.util.ArrayList;
import java.util.List;

import static com.ospx.flubundle.Bundle.args;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SessionServiceTest {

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
        var fixture = new SessionServiceFixture();
        SessionService service = fixture.build();

        assertThat(service.getActive("missing")).isNull();
        assertThat(service.getActive((mindustry.gen.Player) null)).isNull();

        mindustry.gen.Player player = mock(mindustry.gen.Player.class);
        when(player.uuid()).thenReturn("uuid-1");

        Session session = mock(Session.class);
        session.data = new PlayerData("uuid-1", true);
        fixture.login(session);
        assertThat(service.getActive("uuid-1")).isSameAs(session);
        assertThat(service.getActive(player)).isSameAs(session);

        // When data becomes null, getActive returns null
        session.data = null;
        assertThat(service.getActive("uuid-1")).isNull();
        assertThat(service.getActive(player)).isNull();
    }

    @Test
    @DisplayName("streamCached returns cached sessions")
    void streamCached_returnsCachedSessions() {
        var fixture = new SessionServiceFixture();
        SessionService service = fixture.build();
        Session alpha = session("uuid-1", Team.sharded);
        Session beta = session("uuid-2", Team.crux);

        fixture.login(alpha);
        fixture.login(beta);

        List<Session> sessions = service.streamCached().toList();

        assertThat(sessions).containsExactlyInAnyOrder(alpha, beta);
    }

    @Test
    @DisplayName("getAllCachedSnapshot returns stable snapshot independent of later cache changes")
    void getAllCachedSnapshot_returnsStableSnapshotIndependentOfLaterCacheChanges() {
        var fixture = new SessionServiceFixture();
        SessionService service = fixture.build();
        Session alpha = session("uuid-1", Team.sharded);
        Session beta = session("uuid-2", Team.crux);

        fixture.login(alpha);

        List<Session> snapshot = service.getAllCachedSnapshot();

        fixture.login(beta);

        assertThat(snapshot).containsExactly(alpha);
        assertThat(service.getAllCachedSnapshot()).containsExactlyInAnyOrder(alpha, beta);
    }

    @Test
    @DisplayName("findByTeam returns only matching online sessions")
    void findByTeam_returnsOnlyMatchingOnlineSessions() {
        var fixture = new SessionServiceFixture();
        SessionService service = fixture.build();
        Session red = session("uuid-red", Team.sharded);
        Session blue = session("uuid-blue", Team.crux);
        Session offline = sessionWithoutPlayer("uuid-offline");

        fixture.login(red);
        fixture.login(blue);
        fixture.login(offline);

        List<Session> sessions = service.findByTeam(Team.sharded);

        assertThat(sessions).containsExactly(red);
    }

    @Test
    @DisplayName("forEachOnline visits only sessions with online player data")
    void forEachOnline_visitsOnlySessionsWithOnlinePlayerData() {
        var fixture = new SessionServiceFixture();
        SessionService service = fixture.build();
        Session red = session("uuid-red", Team.sharded);
        Session offline = sessionWithoutPlayer("uuid-offline");

        fixture.login(red);
        fixture.login(offline);

        ArrayList<String> visited = new ArrayList<>();

        service.forEachOnline(session -> visited.add(session.data.uuid));

        assertThat(visited).containsExactly("uuid-red");
    }

    @Test
    @DisplayName("broadcastFiltered sends only to sessions matching predicate")
    void broadcastFiltered_sendsOnlyToSessionsMatchingPredicate() {
        var fixture = new SessionServiceFixture();
        SessionService service = fixture.build();
        Session globalOn = session("uuid-on", Team.sharded);
        globalOn.data.globalChatVisible = true;
        Session globalOff = session("uuid-off", Team.crux);
        globalOff.data.globalChatVisible = false;

        fixture.login(globalOn);
        fixture.login(globalOff);

        service.broadcastFiltered("global-chat-format", args("message", "hello"), session -> session.data.globalChatVisible);

        verify(globalOn.locale()).send("global-chat-format", args("message", "hello"));
        verify(globalOff.locale(), never()).send("global-chat-format", args("message", "hello"));
    }

    @Test
    @DisplayName("broadcastFiltered can treat legacy null chat preference as enabled")
    void broadcastFiltered_treatsLegacyNullChatPreferenceAsEnabled() {
        var fixture = new SessionServiceFixture();
        SessionService service = fixture.build();
        Session legacy = session("uuid-legacy", Team.sharded);
        legacy.data.globalChatVisible = null;
        Session disabled = session("uuid-disabled", Team.crux);
        disabled.data.globalChatVisible = false;

        fixture.login(legacy);
        fixture.login(disabled);

        service.broadcastFiltered("global-chat-format", args("message", "hello"), session -> !Boolean.FALSE.equals(session.data.globalChatVisible));

        verify(legacy.locale()).send("global-chat-format", args("message", "hello"));
        verify(disabled.locale(), never()).send("global-chat-format", args("message", "hello"));
    }

    @Test
    @DisplayName("getOrLoadFromDbAsync by uuid resolves from cache first and falls back to async repository")
    void getOrLoadFromDbAsync_resolvesFromCacheFirstAndFallsBackToRepository() throws Exception {
        PlayerDataRepository repository = mock(PlayerDataRepository.class);
        PlayerData offlineUuidPlayer = new PlayerData("uuid-offline", true);

        when(repository.findByUuidAsync("uuid-offline"))
                .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(offlineUuidPlayer));

        var fixture = new SessionServiceFixture();
        fixture.players = repository;
        SessionService service = fixture.build();

        Session online = session("uuid-online", Team.sharded);
        fixture.login(online);

        // Cached online lookups
        assertThat(service.getOrLoadFromDbAsync("uuid-online").toCompletableFuture().get())
                .isSameAs(online.data);
        verify(repository, never()).findByUuidAsync("uuid-online");

        // Offline lookups
        assertThat(service.getOrLoadFromDbAsync("uuid-offline").toCompletableFuture().get())
                .isSameAs(offlineUuidPlayer);
        verify(repository).findByUuidAsync("uuid-offline");

        // Invalid inputs
        assertThat(service.getOrLoadFromDbAsync((String) null).toCompletableFuture().get()).isNull();
        assertThat(service.getOrLoadFromDbAsync("   ").toCompletableFuture().get()).isNull();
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
