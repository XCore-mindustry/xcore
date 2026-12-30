package org.xcore.plugin.service;

import io.avaje.inject.BeanScope;
import io.avaje.inject.spi.AvajeModule;
import io.avaje.inject.spi.Builder;
import mindustry.gen.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.database.repository.MuteDataRepository;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.MuteData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.permission.RolesWorld;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SecurityServiceTest {

    private BeanScope scope;
    private SecurityService securityService;
    private MuteDataRepository muteDataRepository;
    private SessionService sessionService;
    private RolesWorld.MutableClock clock;

    @BeforeEach
    void setUp() {
        clock = new RolesWorld.MutableClock();
        scope = BeanScope.builder()
                .modules(new SecurityServiceModule())
                .bean(Clock.class, clock)
                .forTesting()
                .mock(MuteDataRepository.class)
                .mock(SessionService.class)
                .build();

        securityService = scope.get(SecurityService.class);
        muteDataRepository = scope.get(MuteDataRepository.class);
        sessionService = scope.get(SessionService.class);
    }

    @AfterEach
    void tearDown() {
        scope.close();
    }

    @Test
    @DisplayName("checkMute returns false when mute is missing")
    void checkMute_returnsFalse_whenMuteMissing() {
        var player = mockPlayer("uuid-1");
        when(muteDataRepository.findByUuidAsync("uuid-1")).thenReturn(CompletableFuture.completedFuture(null));

        var result = securityService.checkMute(player);

        assertThat(result.muted()).isFalse();
        assertThat(result.muteData()).isNull();
        assertThat(result.remaining()).isEqualTo(java.time.Duration.ZERO);
        verify(muteDataRepository).findByUuidAsync("uuid-1");
    }

    @Test
    @DisplayName("checkMute returns false and deletes when mute expired")
    void checkMute_returnsFalse_andDeletesMute_whenMuteExpired() {
        var player = mockPlayer("uuid-2");
        when(muteDataRepository.findByUuidAsync("uuid-2")).thenReturn(CompletableFuture.completedFuture(
                MuteData.builder()
                        .expireDate(Instant.now().minusSeconds(30))
                        .adminName("admin")
                        .reason("reason")
                        .build()
        ));

        var result = securityService.checkMute(player);

        assertThat(result.muted()).isFalse();
        assertThat(result.muteData()).isNull();
        verify(muteDataRepository).deleteExpiredAsync(eq("uuid-2"), org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("checkMute returns true with data when mute active")
    void checkMute_returnsTrue_withData_whenMuteActive() {
        var player = mockPlayer("uuid-3");
        var expireDate = Instant.now().plusSeconds(120);
        when(muteDataRepository.findByUuidAsync("uuid-3")).thenReturn(CompletableFuture.completedFuture(
                MuteData.builder()
                        .expireDate(expireDate)
                        .adminName("admin")
                        .reason("rule violation")
                        .build()
        ));

        var result = securityService.checkMute(player);

        assertThat(result.muted()).isTrue();
        assertThat(result.muteData()).isNotNull();
        assertThat(result.muteData().adminName).isEqualTo("admin");
        assertThat(result.muteData().reason).isEqualTo("rule violation");
        assertThat(result.remaining()).isPositive();
    }

    @Test
    @DisplayName("isMuted returns false when mute is missing")
    void isMuted_returnsFalse_whenMuteMissing() {
        var player = mockPlayer("uuid-4");
        when(muteDataRepository.findByUuidAsync("uuid-4")).thenReturn(CompletableFuture.completedFuture(null));

        var result = securityService.isMuted(player);

        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("isMuted returns true when mute active but does not send message")
    void isMuted_returnsTrue_andNoMessage_whenMuteActive() {
        var player = mockPlayer("uuid-5");
        var localization = mock(Localization.class);
        var session = mockSessionWithData();
        when(session.locale()).thenReturn(localization);
        when(sessionService.get(player)).thenReturn(session);
        when(muteDataRepository.findByUuidAsync("uuid-5")).thenReturn(CompletableFuture.completedFuture(
                MuteData.builder()
                        .expireDate(Instant.now().plusSeconds(120))
                        .adminName("admin")
                        .reason("rule violation")
                        .build()
        ));

        var result = securityService.isMuted(player);

        assertThat(result).isTrue();
        verify(localization, never()).send(eq("you-are-muted"), anyMap());
    }

    @Test
    @DisplayName("checkAndNotifyMuted returns false when not muted")
    void checkAndNotifyMuted_returnsFalse_whenNotMuted() {
        var player = mockPlayer("uuid-6");
        when(muteDataRepository.findByUuidAsync("uuid-6")).thenReturn(CompletableFuture.completedFuture(null));

        var result = securityService.checkAndNotifyMuted(player);

        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("checkAndNotifyMuted returns true and sends message when muted and session present")
    void checkAndNotifyMuted_returnsTrue_andSendsMessage_whenMuted_andSessionPresent() {
        var player = mockPlayer("uuid-7");
        var localization = mock(Localization.class);
        var session = mockSessionWithData();
        when(session.locale()).thenReturn(localization);
        when(sessionService.get(player)).thenReturn(session);
        when(muteDataRepository.findByUuidAsync("uuid-7")).thenReturn(CompletableFuture.completedFuture(
                MuteData.builder()
                        .expireDate(Instant.now().plusSeconds(120))
                        .adminName("admin")
                        .reason("rule violation")
                        .build()
        ));

        var result = securityService.checkAndNotifyMuted(player);

        assertThat(result).isTrue();
        verify(localization).send(eq("you-are-muted"), argThat(args -> hasMuteMessageArgs(args, "admin", "rule violation")));
    }

    @Test
    @DisplayName("checkAndNotifyMuted returns true but does not send message when muted and session missing")
    void checkAndNotifyMuted_returnsTrue_andNoMessage_whenMuted_andSessionMissing() {
        var player = mockPlayer("uuid-8");
        when(sessionService.get(player)).thenReturn(null);
        when(muteDataRepository.findByUuidAsync("uuid-8")).thenReturn(CompletableFuture.completedFuture(
                MuteData.builder()
                        .expireDate(Instant.now().plusSeconds(120))
                        .adminName("admin")
                        .reason("rule violation")
                        .build()
        ));

        var result = securityService.checkAndNotifyMuted(player);

        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("checkMute uses in-memory cache on subsequent checks")
    void checkMute_usesInMemoryCache_onSubsequentChecks() {
        var player = mockPlayer("uuid-cached");
        when(muteDataRepository.findByUuidAsync("uuid-cached")).thenReturn(CompletableFuture.completedFuture(null));

        var first = securityService.checkMute(player);
        var second = securityService.checkMute(player);

        assertThat(first.muted()).isFalse();
        assertThat(second.muted()).isFalse();
        verify(muteDataRepository, org.mockito.Mockito.times(1)).findByUuidAsync("uuid-cached");
    }

    @Test
    @DisplayName("setMuted populates in-memory cache without hitting database")
    void setMuted_populatesCache_skippingRepository() {
        var player = mockPlayer("uuid-set");
        var mute = MuteData.builder()
                .expireDate(Instant.now().plusSeconds(60))
                .adminName("admin")
                .reason("test")
                .build();

        securityService.setMuted("uuid-set", mute);

        var result = securityService.checkMute(player);
        assertThat(result.muted()).isTrue();
        verify(muteDataRepository, never()).findByUuidAsync("uuid-set");
    }

    @Test
    @DisplayName("clearMute clears cached mute immediately")
    void clearMute_clearsCachedMute() {
        var player = mockPlayer("uuid-clear");
        var mute = MuteData.builder()
                .expireDate(Instant.now().plusSeconds(60))
                .adminName("admin")
                .reason("test")
                .build();

        securityService.setMuted("uuid-clear", mute);
        assertThat(securityService.isMuted(player)).isTrue();

        securityService.clearMute("uuid-clear");
        assertThat(securityService.isMuted(player)).isFalse();
        verify(muteDataRepository, never()).findByUuidAsync("uuid-clear");
    }

    @Test
    void pendingLookupIsSharedAndCannotUndoNewerModeration() {
        var player = mockPlayer("slow");
        var pending = new CompletableFuture<MuteData>();
        when(muteDataRepository.findByUuidAsync("slow")).thenReturn(pending);
        securityService.preload("slow");
        assertThat(securityService.checkAndNotifyMuted(player)).isTrue();
        assertThat(securityService.isMuted(player)).isTrue();
        verify(muteDataRepository).findByUuidAsync("slow");
        var mute = MuteData.builder().expireDate(Instant.now().plusSeconds(90)).build();
        securityService.setMuted("slow", mute);
        pending.complete(null);
        assertThat(securityService.checkMute(player).muteData()).isSameAs(mute);
    }

    @Test
    void staleLookupCannotRestoreClearedMute() {
        var pending = new CompletableFuture<MuteData>();
        when(muteDataRepository.findByUuidAsync("clear")).thenReturn(pending);
        securityService.preload("clear");
        securityService.clearMute("clear");
        pending.complete(MuteData.builder().expireDate(Instant.now().plusSeconds(90)).build());
        assertThat(securityService.isMuted(mockPlayer("clear"))).isFalse();
    }

    @Test
    void failureDoesNotAuthorizeAndNextLookupCanRecover() {
        var player = mockPlayer("retry");
        when(muteDataRepository.findByUuidAsync("retry"))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("offline")))
                .thenReturn(CompletableFuture.completedFuture(null));
        assertThat(securityService.isMuted(player)).isTrue();
        assertThat(securityService.isMuted(player)).isFalse();
    }

    @Test
    void aMuteLiftedInTheDatabaseEndsWithoutARejoin() {
        var player = mockPlayer("lifted");
        securityService.setMuted("lifted", mute(Duration.ofHours(1)));
        var answer = new CompletableFuture<MuteData>();
        when(muteDataRepository.findByUuidAsync("lifted")).thenReturn(answer);

        clock.advance(Duration.ofSeconds(19));
        securityService.preload("lifted");
        verify(muteDataRepository, never()).findByUuidAsync("lifted");

        clock.advance(Duration.ofSeconds(1));
        securityService.preload("lifted");
        // Until the database answers the mute holds, and it is asked once.
        assertThat(securityService.checkMute(player).muteData()).isNotNull();
        verify(muteDataRepository).findByUuidAsync("lifted");

        answer.complete(null);
        assertThat(securityService.isMuted(player)).isFalse();
    }

    @Test
    void aMuteChangedInTheDatabaseGetsItsNewEnd() {
        var player = mockPlayer("moved");
        securityService.setMuted("moved", mute(Duration.ofHours(1)));
        var shorter = mute(Duration.ofMinutes(5));
        when(muteDataRepository.findByUuidAsync("moved")).thenReturn(CompletableFuture.completedFuture(shorter));

        clock.advance(Duration.ofSeconds(20));

        assertThat(securityService.checkMute(player).muteData()).isSameAs(shorter);
    }

    @Test
    void aMuteHoldsWhileTheDatabaseIsDown() {
        var player = mockPlayer("down");
        var mute = mute(Duration.ofHours(1));
        securityService.setMuted("down", mute);
        when(muteDataRepository.findByUuidAsync("down"))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("offline")))
                .thenReturn(CompletableFuture.completedFuture(null));

        clock.advance(Duration.ofMinutes(5));

        assertThat(securityService.checkMute(player).muteData()).isSameAs(mute);
        assertThat(securityService.isMuted(player)).isFalse();
    }

    @Test
    void aRefreshStartedBeforeANewMuteDoesNotLiftIt() {
        var player = mockPlayer("again");
        securityService.setMuted("again", mute(Duration.ofHours(1)));
        var answer = new CompletableFuture<MuteData>();
        when(muteDataRepository.findByUuidAsync("again")).thenReturn(answer);
        clock.advance(Duration.ofSeconds(20));
        securityService.preload("again");

        var newer = mute(Duration.ofHours(2));
        securityService.setMuted("again", newer);
        answer.complete(null);

        assertThat(securityService.checkMute(player).muteData()).isSameAs(newer);
    }

    private static MuteData mute(Duration length) {
        return MuteData.builder().expireDate(Instant.now().plus(length)).adminName("admin").reason("spam").build();
    }

    private static Player mockPlayer(String uuid) {
        var player = mock(Player.class);
        when(player.uuid()).thenReturn(uuid);
        return player;
    }

    private static Session mockSessionWithData() {
        var session = mock(Session.class);
        session.data = PlayerData.builder().uuid("session-uuid").build();
        return session;
    }

    private static boolean hasMuteMessageArgs(Map<String, Object> args, String adminName, String reason) {
        return adminName.equals(args.get("adminName"))
                && reason.equals(args.get("reason"))
                && args.get("duration") instanceof Long;
    }

    private static final class SecurityServiceModule implements AvajeModule {
        @Override
        public Class<?>[] classes() {
            return new Class<?>[]{SecurityService.class};
        }

        @Override
        public void build(Builder builder) {
            SecurityService$DI.build(builder);
        }
    }
}
