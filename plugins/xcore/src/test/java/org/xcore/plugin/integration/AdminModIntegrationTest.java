package org.xcore.plugin.integration;

import com.google.gson.Gson;
import mindustry.Vars;
import mindustry.core.NetServer;
import mindustry.net.Administration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.service.AdminAuthService;
import org.xcore.plugin.service.DiscordLinkService;
import org.xcore.plugin.service.moderation.ModerationService;
import org.xcore.plugin.ui.menu.DiscordMenu;
import org.xcore.plugin.session.SessionService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class AdminModIntegrationTest {

    private NetServer previousNetServer;
    private Administration admins;
    private NetServer netServer;

    @BeforeEach
    void setUp() {
        previousNetServer = Vars.netServer;
        admins = mock(Administration.class);
        netServer = mock(NetServer.class);
        netServer.admins = admins;
        Vars.netServer = netServer;
    }

    @AfterEach
    void tearDown() {
        Vars.netServer = previousNetServer;
        rollbacks.stop();
    }

    @Test
    @DisplayName("holdVanillaBan delegates to vanilla admin ban")
    void holdVanillaBanDelegatesToVanillaAdminBan() {
        var integration = new AdminModIntegration(
                mock(PlayerDataRepository.class),
                mock(SessionService.class),
                mock(ModerationService.class),
                mock(AdminAuthService.class),
                mock(DiscordLinkService.class),
                mock(DiscordMenu.class),
                new Gson(),
                mock(org.xcore.plugin.concurrent.Async.class),
                mock(org.xcore.plugin.permission.PermissionService.class),
                mock(org.xcore.plugin.permission.TargetHierarchy.class),
                mock(org.xcore.plugin.service.ServerRegistryService.class),
                new org.xcore.plugin.integration.rollback.PlayerRollbackRegistry()
        );

        integration.holdVanillaBan("uuid-1");
        integration.holdVanillaBan("uuid-1");

        verify(admins, times(2)).banPlayerID("uuid-1");
    }

    @Test
    @DisplayName("Discord link request reads the code off the game thread")
    @SuppressWarnings("unchecked")
    void discordLinkRequestUsesAsyncCodeRequest() {
        var sessions = mock(SessionService.class);
        var links = mock(DiscordLinkService.class);
        var integration = new AdminModIntegration(mock(PlayerDataRepository.class), sessions, mock(ModerationService.class),
                mock(AdminAuthService.class), links, mock(DiscordMenu.class), new Gson(),
                mock(org.xcore.plugin.concurrent.Async.class), mock(org.xcore.plugin.permission.PermissionService.class),
                mock(org.xcore.plugin.permission.TargetHierarchy.class),
                mock(org.xcore.plugin.service.ServerRegistryService.class),
                new org.xcore.plugin.integration.rollback.PlayerRollbackRegistry());
        integration.init();
        var handler = org.mockito.ArgumentCaptor.forClass(arc.func.Cons2.class);
        verify(netServer).addPacketHandler(eq("adm_discord_link_req"), handler.capture());
        var player = mock(mindustry.gen.Player.class);
        player.con = mock(mindustry.net.NetConnection.class);
        var session = mock(org.xcore.plugin.session.Session.class);
        session.data = org.xcore.plugin.model.PlayerData.builder().uuid("uuid-1").adminModVersion("1").build();
        when(sessions.get(player)).thenReturn(session);

        handler.getValue().get(player, "");

        verify(links).requestCode(eq(session), eq(false), any());
        verify(links, never()).getOrCreateActiveCode(any(org.xcore.plugin.session.Session.class));

        // The mod shows no reason of its own, so a refusal is told in the chat.
        var locale = mock(org.xcore.plugin.localization.Localization.class);
        when(session.locale()).thenReturn(locale);
        org.mockito.Mockito.doAnswer(call -> {
            call.<java.util.function.Consumer<DiscordLinkService.LinkCodeResult>>getArgument(2)
                    .accept(DiscordLinkService.LinkCodeResult.error("unknown-place"));
            return null;
        }).when(links).requestCode(any(), org.mockito.ArgumentMatchers.anyBoolean(), any());
        try (var ignored = org.mockito.Mockito.mockStatic(mindustry.gen.Call.class)) {
            handler.getValue().get(player, "");
        }
        verify(locale).send("commands-discord-unknown-place", DiscordLinkService.MESSAGE_ARGS);
    }

    @Test
    @DisplayName("The portal list gives other servers their public host and leaves this one's to the client")
    void serverListLeavesTheCurrentHostToTheClient() {
        var pvp = new org.xcore.plugin.service.ServerRegistryService.ServerTemplate("pvp", "PvP", null, "", "", "", 7001, 30);
        var surv = new org.xcore.plugin.service.ServerRegistryService.ServerTemplate("surv", "Survival", null, "", "", "", 7002, 30);
        var list = java.util.List.of(
                new org.xcore.plugin.service.ServerRegistryService.ServerStatus(pvp, 1, 30, true, true, "", "", null, "", 60, 0, "", 0),
                new org.xcore.plugin.service.ServerRegistryService.ServerStatus(surv, 1, 30, true, false, "", "", null, "", 60, 0, "1.2.3.4", 0));

        org.assertj.core.api.Assertions.assertThat(AdminModIntegration.serverList(list)).isEqualTo(":7001,1.2.3.4:7002");
    }

    private final SessionService sessions = mock(SessionService.class);
    private final PlayerDataRepository players = mock(PlayerDataRepository.class);
    private final ModerationService moderation = mock(ModerationService.class);
    private final org.xcore.plugin.concurrent.Async async = mock(org.xcore.plugin.concurrent.Async.class);
    private final org.xcore.plugin.permission.PermissionService permissions =
            mock(org.xcore.plugin.permission.PermissionService.class);
    private final org.xcore.plugin.permission.TargetHierarchy hierarchy =
            mock(org.xcore.plugin.permission.TargetHierarchy.class);
    private final org.xcore.plugin.integration.rollback.PlayerRollbackRegistry rollbacks =
            new org.xcore.plugin.integration.rollback.PlayerRollbackRegistry();
    private final java.util.List<String> rolledBack = new java.util.ArrayList<>();

    private AdminModIntegration integration() {
        return new AdminModIntegration(players, sessions, moderation, mock(AdminAuthService.class),
                mock(DiscordLinkService.class), mock(DiscordMenu.class), new Gson(), async, permissions, hierarchy,
                mock(org.xcore.plugin.service.ServerRegistryService.class), rollbacks);
    }

    @SuppressWarnings("unchecked")
    private arc.func.Cons2<mindustry.gen.Player, String> handler(AdminModIntegration integration, String name) {
        integration.init();
        var handler = org.mockito.ArgumentCaptor.forClass(arc.func.Cons2.class);
        verify(netServer).addPacketHandler(eq(name), handler.capture());
        return handler.getValue();
    }

    private org.xcore.plugin.session.Session session(mindustry.gen.Player player) {
        var session = mock(org.xcore.plugin.session.Session.class, org.mockito.Mockito.RETURNS_DEEP_STUBS);
        session.data = org.xcore.plugin.model.PlayerData.builder().uuid("admin").adminModVersion("2.5").build();
        when(player.uuid()).thenReturn("admin");
        when(sessions.get(player)).thenReturn(session);
        return session;
    }

    @Test
    @DisplayName("A server announces ban rollback only while something can roll players back")
    void banRollbackIsAnnouncedOnlyWithAProvider() {
        var integration = integration();
        org.assertj.core.api.Assertions.assertThat(integration.serverFeatures()).isEmpty();
        var registration = rollbacks.register((admin, uuid, name, pid) -> 0);
        org.assertj.core.api.Assertions.assertThat(integration.serverFeatures())
                .isEqualTo(org.xcore.protocol.packet.mod.ModFeatures.BAN_ROLLBACK);
        registration.close();
        org.assertj.core.api.Assertions.assertThat(integration.serverFeatures()).isEmpty();
    }

    @Test
    @DisplayName("Client features count once per connection and only after the version")
    void clientFeaturesFollowTheVersionOnce() {
        var handler = handler(integration(), org.xcore.protocol.packet.mod.ModFeatures.CLIENT);
        var player = mock(mindustry.gen.Player.class);
        var session = session(player);
        session.data.adminModVersion = null;
        handler.get(player, "tolerant-readers");
        org.assertj.core.api.Assertions.assertThat(session.data.adminModFeatures).isEmpty();
        session.data.adminModVersion = "2.5";
        handler.get(player, "tolerant-readers,future-thing");
        handler.get(player, "other");
        org.assertj.core.api.Assertions.assertThat(session.data.adminModFeatures)
                .containsExactlyInAnyOrder("tolerant-readers", "future-thing");
    }

    @SuppressWarnings("unchecked")
    private void banFlow(boolean banSucceeds) {
        var target = org.xcore.plugin.model.PlayerData.builder().uuid("target").nickname("482").pid(482).build();
        when(players.findByPidAsync(482)).thenReturn(java.util.concurrent.CompletableFuture.completedFuture(target));
        org.mockito.Mockito.doAnswer(call -> {
            var stage = (java.util.concurrent.CompletionStage<Object>) call.getArgument(0);
            var next = (org.xcore.plugin.concurrent.AsyncStage.BiResultConsumer<Object>) call.getArgument(1);
            next.accept(stage.toCompletableFuture().join(), null);
            return null;
        }).when(async).onMain(any(), any());
        org.mockito.Mockito.doAnswer(call -> {
            ((Runnable) call.getArgument(3)).run();
            return null;
        }).when(hierarchy).whenAllowed(any(org.xcore.plugin.session.Session.class), eq("target"), any(String.class),
                any(Runnable.class), any(Runnable.class));
        when(moderation.parseBanTerm("1d")).thenReturn(new org.xcore.plugin.service.moderation.BanTerm(java.time.Duration.ofDays(1)));
        when(moderation.parseBanTerm("perm")).thenReturn(org.xcore.plugin.service.moderation.BanTerm.PERMANENT);
        var result = banSucceeds
                ? org.xcore.plugin.service.moderation.ModerationResult.success(new org.xcore.plugin.model.BanData())
                : org.xcore.plugin.service.moderation.ModerationResult.<org.xcore.plugin.model.BanData>failure("no");
        when(moderation.ban(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(result));
        rollbacks.register((admin, uuid, name, pid) -> {
            rolledBack.add(uuid + " " + pid);
            return 1;
        });
    }

    @Test
    @DisplayName("A ban with rollback rolls back the target it banned, by its id and never by a name")
    void aSuccessfulBanRollsTheTargetBack() {
        banFlow(true);
        var handler = handler(integration(), "take_ban_data");
        var player = mock(mindustry.gen.Player.class);
        session(player);
        when(permissions.has(player, org.xcore.plugin.permission.PermissionNodes.MODERATION_BAN)).thenReturn(true);
        handler.get(player, "{\"pid\":482,\"name\":\"482\",\"reason\":\"x\",\"duration\":\"1d\"}");
        org.assertj.core.api.Assertions.assertThat(rolledBack).isEmpty();
        handler.get(player, "{\"pid\":482,\"name\":\"482\",\"reason\":\"x\",\"duration\":\"1d\",\"rollback\":true}");
        org.assertj.core.api.Assertions.assertThat(rolledBack).containsExactly("target 482");
    }

    @Test
    @DisplayName("perm bans for good, and a term the server refuses bans nobody and returns the form")
    void permanentAndRefusedTerms() {
        banFlow(true);
        var previousNet = Vars.net;
        Vars.net = mock(mindustry.net.Net.class);
        try {
            var handler = handler(integration(), "take_ban_data");
            var player = mock(mindustry.gen.Player.class);
            player.con = mock(mindustry.net.NetConnection.class);
            var session = session(player);
            when(permissions.has(player, org.xcore.plugin.permission.PermissionNodes.MODERATION_BAN)).thenReturn(true);

            handler.get(player, "{\"pid\":482,\"name\":\"482\",\"reason\":\"x\",\"duration\":\"1001d\"}");
            verify(moderation, org.mockito.Mockito.never()).ban(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean());
            verify(session.locale()).send(eq("error-wrong-ban-period"), any());

            handler.get(player, "{\"pid\":482,\"name\":\"482\",\"reason\":\"x\",\"duration\":\"perm\"}");
            verify(moderation).ban(any(), any(), eq("x"), org.mockito.ArgumentMatchers.isNull(), eq(true));
        } finally {
            Vars.net = previousNet;
        }
    }

    @Test
    @DisplayName("A ban asked for on one map rolls nobody back once another has loaded, and says so")
    void aMapChangeDuringTheBanSkipsTheRollback() {
        banFlow(true);
        rollbacks.init();
        var banned = java.util.concurrent.CompletableFuture.completedFuture(
                org.xcore.plugin.service.moderation.ModerationResult.success(new org.xcore.plugin.model.BanData()));
        when(moderation.ban(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean())).thenAnswer(call -> {
            arc.Events.fire(new mindustry.game.EventType.WorldLoadEvent());
            return banned;
        });
        var handler = handler(integration(), "take_ban_data");
        var player = mock(mindustry.gen.Player.class);
        var session = session(player);
        when(permissions.has(player, org.xcore.plugin.permission.PermissionNodes.MODERATION_BAN)).thenReturn(true);
        handler.get(player, "{\"pid\":482,\"name\":\"482\",\"reason\":\"x\",\"duration\":\"1d\",\"rollback\":true}");
        org.assertj.core.api.Assertions.assertThat(rolledBack).isEmpty();
        verify(session.locale()).send(eq("ban-rollback-map-changed"), any());
        verify(session.locale()).send(eq("commands-ban-success"), any());
    }

    @Test
    @DisplayName("A refused ban rolls nobody back")
    void aRefusedBanRollsNobodyBack() {
        banFlow(false);
        var previousNet = Vars.net;
        Vars.net = mock(mindustry.net.Net.class);
        try {
            var handler = handler(integration(), "take_ban_data");
            var player = mock(mindustry.gen.Player.class);
            player.con = mock(mindustry.net.NetConnection.class);
            session(player);
            when(permissions.has(player, org.xcore.plugin.permission.PermissionNodes.MODERATION_BAN)).thenReturn(true);
            handler.get(player, "{\"pid\":482,\"name\":\"482\",\"duration\":\"1d\",\"rollback\":true}");
            org.assertj.core.api.Assertions.assertThat(rolledBack).isEmpty();
        } finally {
            Vars.net = previousNet;
        }
    }
}
