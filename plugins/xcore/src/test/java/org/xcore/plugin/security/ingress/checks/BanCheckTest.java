package org.xcore.plugin.security.ingress.checks;

import mindustry.Vars;
import mindustry.core.NetServer;
import mindustry.net.Administration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.ospx.flubundle.Bundle;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.RealStorageExecutor;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.security.alts.AltsGuard;
import org.xcore.plugin.security.ingress.AccessResult;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("BanCheck")
class BanCheckTest {

    private IngressChecksTestSupport.VarsState varsState;
    private Administration admins;
    private BanDataRepository banDataRepository;
    private Async async;
    private AltsGuard altsGuard;
    private BanCheck check;

    @BeforeEach
    void setUp() {
        varsState = IngressChecksTestSupport.captureVarsState();

        admins = mock(Administration.class);
        var netServer = mock(NetServer.class);
        netServer.admins = admins;
        Vars.netServer = netServer;

        // Ingress runs on an executor; a synchronous dispatcher keeps these assertions
        // about ban semantics rather than about scheduling.
        async = new Async(RealStorageExecutor.create(), Runnable::run);
        banDataRepository = mock(BanDataRepository.class);
        var bundle = IngressChecksTestSupport.testBundle();
        var secretsConfig = new TomlSecretsConfig();
        secretsConfig.externalLinks.discordUrl = "https://discord.example";

        altsGuard = mock(AltsGuard.class);
        check = new BanCheck(banDataRepository, bundle, secretsConfig, async, altsGuard, new TomlXcoreConfig());
    }

    @AfterEach
    void tearDown() {
        varsState.restore();
    }

    @Test
    @DisplayName("shouldAllow_whenNoActiveBanAndNotBannedInAdmins")
    void shouldAllow_whenNoActiveBanAndNotBannedInAdmins() {
        var con = new IngressChecksTestSupport.DummyConnection("1.1.1.1");
        var packet = IngressChecksTestSupport.newPacket();
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(null);
        when(admins.isIPBanned(con.address)).thenReturn(false);
        when(admins.isSubnetBanned(con.address)).thenReturn(false);
        when(admins.isIDBanned(packet.uuid)).thenReturn(false);

        var result = check.check(con, packet);

        assertThat(result).isSameAs(AccessResult.Allowed.INSTANCE);
    }

    @Test
    @DisplayName("shouldUnbanAndDeleteAndAllow_whenBanIsExpired")
    void shouldUnbanAndDeleteAndAllow_whenBanIsExpired() {
        var con = new IngressChecksTestSupport.DummyConnection("1.1.1.1");
        var packet = IngressChecksTestSupport.newPacket();
        var ban = BanData.builder()
                .uuid(packet.uuid)
                .ip(con.address)
                .name("Player")
                .adminName("Admin")
                .reason("Reason")
                .expireDate(Instant.now().minusSeconds(1))
                .build();
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(ban);

        var result = check.check(con, packet);

        assertThat(result).isSameAs(AccessResult.Allowed.INSTANCE);
        verify(admins).unbanPlayerID(packet.uuid);
        verify(admins).unbanPlayerIP(con.address);
        verify(banDataRepository).deleteExpired(packet.uuid, con.address);
    }

    @Test
    @DisplayName("expiredBan_doesNotTouchAdminRegistryFromIngressThread")
    void expiredBan_doesNotTouchAdminRegistryFromIngressThread() {
        // Stand in for a game thread that has not drained yet. The ingress executor is
        // not the game thread, so the registry write must be waiting, not applied inline.
        List<Runnable> marshalled = new ArrayList<>();
        check = new BanCheck(banDataRepository, IngressChecksTestSupport.testBundle(),
                new TomlSecretsConfig(), new Async(RealStorageExecutor.create(), marshalled::add), altsGuard,
                new TomlXcoreConfig());

        var con = new IngressChecksTestSupport.DummyConnection("1.1.1.1");
        var packet = IngressChecksTestSupport.newPacket();
        var ban = BanData.builder()
                .uuid(packet.uuid)
                .ip(con.address)
                .name("Player")
                .adminName("Admin")
                .reason("Reason")
                .expireDate(Instant.now().minusSeconds(1))
                .build();
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(ban);

        var result = check.check(con, packet);

        // The decision must not wait on the registry write: the ban is expired either way.
        assertThat(result).isSameAs(AccessResult.Allowed.INSTANCE);
        assertThat(marshalled).as("registry write must be queued for the game thread").hasSize(1);
        verify(admins, never()).unbanPlayerID(anyString());
        verify(admins, never()).unbanPlayerIP(anyString());

        marshalled.forEach(Runnable::run);

        verify(admins).unbanPlayerID(packet.uuid);
        verify(admins).unbanPlayerIP(con.address);
        // The row delete is not game state, so it stays on the ingress thread.
        verify(banDataRepository).deleteExpired(packet.uuid, con.address);
    }

    @Test
    @DisplayName("a ban that holds beside an expired one refuses the player, and Mindustry's list keeps them")
    void activeBanBehindAnExpiredOne() {
        var con = new IngressChecksTestSupport.DummyConnection("1.1.1.1");
        var packet = IngressChecksTestSupport.newPacket();
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(BanData.builder().uuid(packet.uuid)
                .expireDate(Instant.now().minusSeconds(1)).build());
        when(banDataRepository.findActive(packet.uuid, con.address)).thenReturn(BanData.builder().uuid(packet.uuid).build());

        assertThat(check.check(con, packet)).isInstanceOfSatisfying(AccessResult.Denied.class,
                denied -> assertThat(denied.reason()).isEqualTo("tempban-content"));
        verify(admins, never()).unbanPlayerID(any());
        verify(admins, never()).unbanPlayerIP(any());
    }

    @Test
    @DisplayName("a check that fails before Mindustry's list is lifted keeps the expired row, so the next join lifts it")
    void failedLookupKeepsTheExpiredRow() {
        var con = new IngressChecksTestSupport.DummyConnection("1.1.1.1");
        var packet = IngressChecksTestSupport.newPacket();
        when(admins.isIDBanned(packet.uuid)).thenReturn(true);
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(BanData.builder().uuid(packet.uuid)
                .expireDate(Instant.now().minusSeconds(1)).build());
        when(banDataRepository.findActive(packet.uuid, con.address))
                .thenThrow(new IllegalStateException("MongoDB is away")).thenReturn(null);

        assertThatThrownBy(() -> check.check(con, packet)).isInstanceOf(IllegalStateException.class);
        verify(banDataRepository, never()).deleteExpired(any(), any());

        assertThat(check.check(con, packet)).isSameAs(AccessResult.Allowed.INSTANCE);
        var inOrder = inOrder(admins, banDataRepository);
        inOrder.verify(admins).unbanPlayerID(packet.uuid);
        inOrder.verify(banDataRepository).deleteExpired(packet.uuid, con.address);
    }

    @Test
    @DisplayName("the admin registry is read when the check is prepared, not when it runs beside the game thread")
    void registryIsReadOnTheGameThread() throws Exception {
        var con = new IngressChecksTestSupport.DummyConnection("1.1.1.1");
        var packet = IngressChecksTestSupport.newPacket();
        when(admins.isIDBanned(packet.uuid)).thenReturn(true);

        var prepared = check.prepare(con, packet);
        verify(admins).isIDBanned(packet.uuid);
        verify(banDataRepository, never()).find(packet.uuid, con.address);
        clearInvocations(admins);

        assertThat(prepared.call()).isInstanceOfSatisfying(AccessResult.Denied.class, denied ->
                assertThat(denied.reason()).isEqualTo("ban-content"));
        verifyNoInteractions(admins);
    }

    @Test
    @DisplayName("shouldDenyWithReason_whenBanIsActive")
    void shouldDenyWithReason_whenBanIsActive() {
        var con = new IngressChecksTestSupport.DummyConnection("1.1.1.1");
        var packet = IngressChecksTestSupport.newPacket();
        var ban = BanData.builder()
                .uuid(packet.uuid)
                .ip(con.address)
                .name("Player")
                .adminName("Admin")
                .reason("griefing")
                .expireDate(Instant.now().plusSeconds(3600))
                .build();
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(ban);

        // Surface the reason field directly in test output to validate formatting arguments.
        Bundle bundle = new Bundle(Locale.ENGLISH) {
            @Override
            public Locale resolveLocale(String code) {
                return Locale.ENGLISH;
            }

            @Override
            public Locale resolveLocale(Locale locale) {
                return locale == null ? Locale.ENGLISH : locale;
            }

            @Override
            public String format(Locale locale, String id, Map<String, Object> args) {
                if ("tempban-content".equals(id)) {
                    return "tempban: " + args.get("reason");
                }
                return id;
            }
        };
        check = new BanCheck(banDataRepository, bundle, new TomlSecretsConfig(), async, altsGuard, new TomlXcoreConfig());

        var result = check.check(con, packet);

        assertThat(result).isInstanceOfSatisfying(AccessResult.Denied.class,
                denied -> assertThat(denied.reason()).contains("griefing"));
    }

    @Test
    @DisplayName("shouldDeny_whenIpIsBannedInAdmins")
    void shouldDeny_whenIpIsBannedInAdmins() {
        assertDeniedWhenAdminsBanState(true, false, false);
    }

    @Test
    @DisplayName("shouldDeny_whenSubnetIsBannedInAdmins")
    void shouldDeny_whenSubnetIsBannedInAdmins() {
        assertDeniedWhenAdminsBanState(false, true, false);
    }

    @Test
    @DisplayName("shouldDeny_whenIdIsBannedInAdmins")
    void shouldDeny_whenIdIsBannedInAdmins() {
        assertDeniedWhenAdminsBanState(false, false, true);
    }

    private void assertDeniedWhenAdminsBanState(boolean ipBanned, boolean subnetBanned, boolean idBanned) {
        var con = new IngressChecksTestSupport.DummyConnection("1.1.1.1");
        var packet = IngressChecksTestSupport.newPacket();
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(null);
        when(admins.isIPBanned(con.address)).thenReturn(ipBanned);
        when(admins.isSubnetBanned(con.address)).thenReturn(subnetBanned);
        when(admins.isIDBanned(packet.uuid)).thenReturn(idBanned);

        var result = check.check(con, packet);

        assertThat(result).isInstanceOfSatisfying(AccessResult.Denied.class,
                denied -> assertThat(denied.reason()).isEqualTo("ban-content"));
    }

    @Test
    @DisplayName("flaggedAccount_isRefusedWithTheRootBan")
    void flaggedAccount_isRefusedWithTheRootBan() {
        var con = new IngressChecksTestSupport.DummyConnection("2.2.2.2");
        var packet = IngressChecksTestSupport.newPacket();
        var root = BanData.builder().uuid("banned-uuid").name("Old").reason("griefing").build();
        root.banId = 77;
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(null);
        when(altsGuard.enforcing()).thenReturn(true);
        when(altsGuard.heldBy(eq(packet.uuid), any())).thenReturn(root);

        var result = check.check(con, packet);

        assertThat(result).isInstanceOf(AccessResult.Denied.class);
        verify(altsGuard, org.mockito.Mockito.timeout(2000)).recordRefused(packet.uuid, packet.usid, "2.2.2.2", "Player");
    }

    @Test
    @DisplayName("expiredBan_stillPassesTheFlagGate")
    void expiredBan_stillPassesTheFlagGate() {
        var con = new IngressChecksTestSupport.DummyConnection("2.2.2.2");
        var packet = IngressChecksTestSupport.newPacket();
        var expired = BanData.builder().uuid(packet.uuid).name("Player")
                .expireDate(Instant.now().minusSeconds(1)).build();
        var root = BanData.builder().uuid("banned-uuid").name("Old").reason("griefing").build();
        root.banId = 78;
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(expired);
        when(altsGuard.enforcing()).thenReturn(true);
        when(altsGuard.heldBy(eq(packet.uuid), any())).thenReturn(root);

        assertThat(check.check(con, packet)).isInstanceOf(AccessResult.Denied.class);
        verify(banDataRepository).deleteExpired(packet.uuid, con.address);
    }

    @Test
    @DisplayName("slowFlagRead_letsThePlayerIn")
    void slowFlagRead_letsThePlayerIn() {
        var con = new IngressChecksTestSupport.DummyConnection("2.2.2.2");
        var packet = IngressChecksTestSupport.newPacket();
        var root = BanData.builder().uuid("banned-uuid").name("Old").build();
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(null);
        when(altsGuard.enforcing()).thenReturn(true);
        when(altsGuard.heldBy(eq(packet.uuid), any())).thenAnswer(invocation -> {
            Thread.sleep(BanCheck.FLAG_DEADLINE.toMillis() * 4);
            return root;
        });

        long started = System.nanoTime();
        assertThat(check.check(con, packet)).isSameAs(AccessResult.Allowed.INSTANCE);
        assertThat(java.time.Duration.ofNanos(System.nanoTime() - started)).isLessThan(BanCheck.FLAG_DEADLINE.multipliedBy(3));
    }

    @Test
    @DisplayName("flagRead_fitsInASmallHandshakeBudget")
    void flagRead_fitsInASmallHandshakeBudget() {
        var config = new TomlXcoreConfig();
        config.server.ingressHandshakeBudgetMillis = 200;
        check = new BanCheck(banDataRepository, IngressChecksTestSupport.testBundle(), new TomlSecretsConfig(), async,
                altsGuard, config);
        var con = new IngressChecksTestSupport.DummyConnection("2.2.2.2");
        var packet = IngressChecksTestSupport.newPacket();
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(null);
        when(altsGuard.enforcing()).thenReturn(true);
        when(altsGuard.heldBy(eq(packet.uuid), any())).thenAnswer(invocation -> {
            Thread.sleep(1_000);
            return BanData.builder().uuid("banned-uuid").build();
        });

        long started = System.nanoTime();
        assertThat(check.check(con, packet)).isSameAs(AccessResult.Allowed.INSTANCE);
        // The read gives up with what the budget leaves (200 - 100 ms margin), well inside the budget.
        assertThat(java.time.Duration.ofNanos(System.nanoTime() - started)).isLessThan(java.time.Duration.ofMillis(190));
        verify(altsGuard).heldBy(eq(packet.uuid),
                org.mockito.ArgumentMatchers.argThat(timeout -> timeout.compareTo(java.time.Duration.ofMillis(100)) <= 0));
    }

    @Test
    @DisplayName("flagDeadline_isZeroWhenTheBudgetIsSpent")
    void flagDeadline_isZeroWhenTheBudgetIsSpent() {
        long longAgo = System.nanoTime() - java.time.Duration.ofSeconds(5).toNanos();
        assertThat(check.flagDeadline(longAgo)).isEqualTo(java.time.Duration.ZERO);
        assertThat(check.flagDeadline(System.nanoTime())).isEqualTo(BanCheck.FLAG_DEADLINE);
    }

    @Test
    @DisplayName("flagDeadline_underOneMillisecondCountsAsSpent")
    void flagDeadline_underOneMillisecondCountsAsSpent() {
        var config = new TomlXcoreConfig();
        config.server.ingressHandshakeBudgetMillis = 1;
        check = new BanCheck(banDataRepository, IngressChecksTestSupport.testBundle(), new TomlSecretsConfig(), async,
                altsGuard, config);
        // 1 ms budget, 100 ms margin: nothing is left, and a fraction of a millisecond is never passed down.
        assertThat(check.flagDeadline(System.nanoTime())).isEqualTo(java.time.Duration.ZERO);
        long almost = System.nanoTime() - java.time.Duration.ofMillis(1900).toNanos() + 500_000;
        assertThat(new BanCheck(banDataRepository, IngressChecksTestSupport.testBundle(), new TomlSecretsConfig(), async,
                altsGuard, new TomlXcoreConfig()).flagDeadline(almost).toNanos() % 1_000_000).isZero();
    }

    @Test
    @DisplayName("nativeBan_isWrittenToTheLedger")
    void nativeBan_isWrittenToTheLedger() {
        var con = new IngressChecksTestSupport.DummyConnection("4.4.4.4");
        var packet = IngressChecksTestSupport.newPacket();
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(null);
        when(admins.isIDBanned(packet.uuid)).thenReturn(true);

        assertThat(check.check(con, packet)).isInstanceOf(AccessResult.Denied.class);
        verify(altsGuard, org.mockito.Mockito.timeout(2000)).recordRefused(packet.uuid, packet.usid, "4.4.4.4", "Player");
    }

    @Test
    @DisplayName("flagLookupFailure_letsThePlayerIn")
    void flagLookupFailure_letsThePlayerIn() {
        var con = new IngressChecksTestSupport.DummyConnection("2.2.2.2");
        var packet = IngressChecksTestSupport.newPacket();
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(null);
        when(altsGuard.enforcing()).thenReturn(true);
        when(altsGuard.heldBy(eq(packet.uuid), any())).thenThrow(new IllegalStateException("down"));

        assertThat(check.check(con, packet)).isSameAs(AccessResult.Allowed.INSTANCE);
    }

    @Test
    @DisplayName("refusedBan_isWrittenToTheLedger")
    void refusedBan_isWrittenToTheLedger() {
        var con = new IngressChecksTestSupport.DummyConnection("3.3.3.3");
        var packet = IngressChecksTestSupport.newPacket();
        var ban = BanData.builder().uuid(packet.uuid).name("Player").build();
        ban.banId = 5;
        when(banDataRepository.find(packet.uuid, con.address)).thenReturn(ban);

        check.check(con, packet);

        org.mockito.Mockito.verify(altsGuard, org.mockito.Mockito.timeout(2000))
                .recordRefused(packet.uuid, packet.usid, "3.3.3.3", "Player");
    }
}
