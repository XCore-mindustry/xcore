package org.xcore.plugin.service;

import io.avaje.inject.BeanScope;
import io.avaje.inject.spi.AvajeModule;
import io.avaje.inject.spi.Builder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.localization.TranslatorLanguagesProvider;
import org.xcore.plugin.localization.TranslatorLanguagesProvider$DI;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FindServiceTest {

    private BeanScope scope;
    private FindService findService;
    private SessionService sessionService;
    private PlayerDataRepository players;

    @BeforeEach
    void setUp() {
        scope = BeanScope.builder()
                .modules(new FindServiceModule())
                .forTesting()
                .mock(SessionService.class)
                .mock(PlayerDataRepository.class)
                .mock(TranslationFallbackService.class, provider ->
                        when(provider.supports(org.mockito.ArgumentMatchers.anyString())).thenReturn(true))
                .build();

        findService = scope.get(FindService.class);
        sessionService = scope.get(SessionService.class);
        players = scope.get(PlayerDataRepository.class);
    }

    @AfterEach
    void tearDown() {
        if (scope != null) scope.close();
    }

    @Test
    @DisplayName("findTranslatorLanguage returns matching prefix")
    void findTranslatorLanguage_returnsMatchingPrefix() {
        var result = findService.findTranslatorLanguage("en_US");

        assertThat(result).isEqualTo("en");
    }

    @Test
    @DisplayName("findTranslatorLanguage returns null when no match")
    void findTranslatorLanguage_returnsNull_whenNoMatch() {
        var result = findService.findTranslatorLanguage("zz_ZZ");

        assertThat(result).isNull();
    }

    @Test
    @DisplayName("playerData by pid prefix loads an offline player from storage")
    void playerData_byPidPrefix_loadsOfflinePlayerFromStorage() {
        var expected = PlayerData.builder().pid(12).uuid("uuid-12").build();
        when(players.findByPid(12)).thenReturn(expected);

        var result = findService.playerData("#12");

        assertThat(result).isSameAs(expected);
        verify(players).findByPid(12);
    }

    @Test
    @DisplayName("playerData by uuid delegates to SessionService")
    void playerData_byUuid_delegatesToSessionService() {
        var expected = PlayerData.builder().uuid("uuid-1").build();
        when(sessionService.getOrLoadFromDb("uuid-1")).thenReturn(expected);

        var result = findService.playerData("uuid-1");

        assertThat(result).isSameAs(expected);
        verify(sessionService).getOrLoadFromDb("uuid-1");
    }

    @Test
    @DisplayName("playerById returns null when input has no hash prefix")
    void playerById_returnsNull_whenNoHashPrefix() {
        var result = findService.playerById("12");

        assertThat(result).isNull();
    }

    @Test
    void asyncLookupFallsBackToUsernameWhenPidIsMissing() {
        var fixture = new FindServiceFixture();
        var missingPid = new CompletableFuture<PlayerData>();
        var player = new PlayerData("uuid-player", true);
        when(fixture.players.findByPidAsync(123)).thenReturn(missingPid);
        when(fixture.players.findByUsernameAsync("123")).thenReturn(CompletableFuture.completedFuture(player));
        var find = fixture.build();

        var result = find.resolvePlayerDataAsync("123").toCompletableFuture();

        assertThat(result).isNotDone();
        verify(fixture.players, never()).findByUsernameAsync("123");
        missingPid.complete(null);
        assertThat(result).isCompletedWithValue(player);
    }

    @Test
    void asyncLookupUsesTheUuidCacheValueCapturedBeforeStorage() {
        var fixture = new FindServiceFixture();
        var usernameLookup = new CompletableFuture<PlayerData>();
        when(fixture.players.findByUsernameAsync("uuid-player")).thenReturn(usernameLookup);
        var find = fixture.build();
        var original = online("uuid-player", 1);
        fixture.sessions.login(original);

        var result = find.resolvePlayerDataAsync("uuid-player").toCompletableFuture();
        fixture.sessions.login(online("uuid-player", 2));
        usernameLookup.complete(null);

        assertThat(result).isCompletedWithValue(original.data);
        verify(fixture.players, never()).findByUuidAsync("uuid-player");
    }

    @Test
    @DisplayName("findOnlineByPid returns matching online session, including negative pids, and null when offline or unassigned")
    void findOnlineByPid_returnsMatchingOnlineSessionAndNullWhenOfflineOrUnassigned() {
        var fixture = new FindServiceFixture();
        var find = fixture.build();
        Session online = online("uuid-42", 42);
        fixture.sessions.login(online);
        Session eventPlayer = online("uuid-event", -5);
        fixture.sessions.login(eventPlayer);

        assertThat(find.findOnlineByPid(42)).isSameAs(online);
        assertThat(find.findOnlineByPid(-5)).isSameAs(eventPlayer);
        assertThat(find.findOnlineByPid(999)).isNull();
        assertThat(find.findOnlineByPid(-1)).isNull();
        assertThat(find.findOnlineByPid(PlayerPids.NONE)).isNull();
    }

    @Test
    @DisplayName("getOrLoadFromDbAsync by pid resolves from cache first and falls back to async repository")
    void getOrLoadFromDbAsyncByPid_resolvesFromCacheFirstAndFallsBackToRepository() throws Exception {
        var fixture = new FindServiceFixture();
        PlayerData offline = new PlayerData("uuid-offline-pid", true);
        offline.pid = 77;
        when(fixture.players.findByPidAsync(77)).thenReturn(CompletableFuture.completedFuture(offline));
        var find = fixture.build();
        Session online = online("uuid-online", 10);
        fixture.sessions.login(online);

        assertThat(find.getOrLoadFromDbAsync(10).toCompletableFuture().get()).isSameAs(online.data);
        verify(fixture.players, never()).findByPidAsync(10);
        assertThat(find.getOrLoadFromDbAsync(77).toCompletableFuture().get()).isSameAs(offline);
        assertThat(find.getOrLoadFromDbAsync(PlayerPids.NONE).toCompletableFuture().get()).isNull();
    }

    private static Session online(String uuid, int pid) {
        Session session = mock(Session.class);
        session.data = new PlayerData(uuid, true);
        session.data.pid = pid;
        return session;
    }

    private static final class FindServiceModule implements AvajeModule {
        @Override
        public Class<?>[] classes() {
            return new Class<?>[]{FindService.class, TranslatorLanguagesProvider.class};
        }

        @Override
        public void build(Builder builder) {
            TranslatorLanguagesProvider$DI.build(builder);
            FindService$DI.build(builder);
        }
    }
}
