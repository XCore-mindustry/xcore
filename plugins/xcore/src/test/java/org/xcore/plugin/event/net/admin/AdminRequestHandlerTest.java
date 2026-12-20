package org.xcore.plugin.event.net.admin;

import com.google.gson.Gson;
import mindustry.game.Team;
import mindustry.gen.AdminRequestCallPacket;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import mindustry.net.Packets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.integration.AdminModIntegration;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.permission.RolesWorld;
import org.xcore.plugin.permission.grant.GrantDocument;
import org.xcore.plugin.permission.role.PermissionModelLoader;
import org.xcore.plugin.permission.role.PermissionSet;
import org.xcore.plugin.service.moderation.ModerationService;
import org.xcore.plugin.service.network.RedisObserverStateStore;
import org.xcore.plugin.session.ObserverService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.menu.BanMenu;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The admin menu of the client: who may use it, and on whom. */
class AdminRequestHandlerTest {

    private SessionService sessionService;
    /** The sessions the permission checks read, apart from the ones the handler itself uses. */
    private SessionService registry;
    private BanMenu banMenu;
    private ModerationService moderationService;
    private RedisObserverStateStore observerStateStore;
    private AdminRequestHandler handler;

    @BeforeEach
    void setUp() {
        sessionService = mock(SessionService.class);
        registry = mock(SessionService.class);
        banMenu = mock(BanMenu.class);
        moderationService = mock(ModerationService.class);
        observerStateStore = mock(RedisObserverStateStore.class);
        handler = new AdminRequestHandler(sessionService,
                new ObserverService(sessionService, observerStateStore,
                        new Async(InlineStorageExecutor.create(), Runnable::run)),
                banMenu, mock(AdminModIntegration.class), new Gson(),
                RolesWorld.permissions(() -> registry), moderationService,
                new Async(InlineStorageExecutor.create(), Runnable::run),
                mock(org.xcore.plugin.service.moderation.AuditService.class));
    }

    /** An online player; an admin holds the role admin and has logged in. */
    private Player player(String uuid, boolean admin) {
        Player player = mock(Player.class);
        when(player.uuid()).thenReturn(uuid);
        when(player.plainName()).thenReturn(uuid);
        when(player.coloredName()).thenReturn(uuid);
        player.admin = admin;
        player.con = mock(NetConnection.class);
        player.con.player = player;
        Session session = mock(Session.class);
        session.player = player;
        session.permissionSet = PermissionSet.EMPTY;
        if (admin) {
            RolesWorld.asAdmin(session);
        }
        when(registry.get(uuid)).thenReturn(session);
        return player;
    }

    private void request(Player from, Player target, Packets.AdminAction action) {
        request(from, target, action, null);
    }

    private void request(Player from, Player target, Packets.AdminAction action, Object params) {
        AdminRequestCallPacket packet = new AdminRequestCallPacket();
        packet.other = target;
        packet.action = action;
        packet.params = params;
        handler.handle(from.con, packet);
    }

    private Session sessionFor(Player player) {
        Session session = mock(Session.class);
        session.player = player;
        when(sessionService.get(player)).thenReturn(session);
        return session;
    }

    @Test
    @DisplayName("An admin kicks a player")
    void adminKicksPlayer() {
        Player target = player("target", false);

        request(player("admin", true), target, Packets.AdminAction.kick);

        verify(target).kick(Packets.KickReason.kick);
        verify(sessionService).broadcast(anyString(), any());
        verify(moderationService).recordKick("target", PlayerPids.NONE, "target", org.xcore.plugin.service.moderation.ModerationActor.of("admin", null));
    }

    @Test
    @DisplayName("A packet from a player who is not an admin is ignored, whatever the action")
    void playerIsIgnored() {
        Player target = player("target", false);
        Player sender = player("player", false);

        for (Packets.AdminAction action : Packets.AdminAction.values()) {
            request(sender, target, action);
        }

        verify(target, never()).kick(any(Packets.KickReason.class));
        verifyNoInteractions(sessionService, banMenu, moderationService);
    }

    @Test
    @DisplayName("An admin cannot act on another admin")
    void adminCannotTargetAdmin() {
        Player target = player("other-admin", true);
        Player admin = player("admin", true);

        request(admin, target, Packets.AdminAction.kick);
        request(admin, target, Packets.AdminAction.ban);

        verify(target, never()).kick(any(Packets.KickReason.class));
        verifyNoInteractions(sessionService, banMenu, moderationService);
    }

    @Test
    @DisplayName("An admin can act on themselves, as before")
    void adminCanTargetSelf() {
        Player admin = player("admin", true);

        request(admin, admin, Packets.AdminAction.kick);

        verify(admin).kick(Packets.KickReason.kick);
    }

    @Test
    @DisplayName("An admin with set-team moves the target the way the command does")
    void adminSwitchesTeam() {
        Player target = player("target", false);
        sessionFor(target);

        request(player("admin", true), target, Packets.AdminAction.switchTeam, Team.crux);

        verify(target).clearUnit();
        verify(target).team(Team.crux);
    }

    @Test
    @DisplayName("A team switch rejects a cached session belonging to another connection with the same UUID")
    void teamSwitchRejectsMismatchedSession() {
        var target = player("target", false);
        var cachedPlayer = player("target", true);
        var targetSession = sessionFor(target);
        targetSession.player = cachedPlayer;

        request(player("admin", true), target, Packets.AdminAction.switchTeam, Team.crux);

        verify(sessionService).get(target);
        verify(target, never()).clearUnit();
        verify(target, never()).team(any(Team.class));
        verify(cachedPlayer, never()).clearUnit();
        verify(cachedPlayer, never()).team(any(Team.class));
        verifyNoInteractions(observerStateStore);
    }

    @Test
    @DisplayName("Switching a spectator to a real team clears their observer state")
    void adminSwitchesSpectatorTeam() {
        Player target = player("target", false);
        Session targetSession = sessionFor(target);
        when(targetSession.observing()).thenReturn(true);
        when(sessionService.get("target")).thenReturn(targetSession);

        request(player("admin", true), target, Packets.AdminAction.switchTeam, Team.crux);

        verify(targetSession).endObserving();
        verify(observerStateStore).deleteAsync("target");
        verify(target).clearUnit();
        verify(target).team(Team.crux);
    }

    @Test
    @DisplayName("Assigning the observer team keeps the observer state, as the command does")
    void adminSwitchesToObserverTeam() {
        Player target = player("target", false);
        Session targetSession = sessionFor(target);
        when(targetSession.observing()).thenReturn(true);

        request(player("admin", true), target, Packets.AdminAction.switchTeam, Team.get(255));

        verify(targetSession, never()).endObserving();
        verify(observerStateStore, never()).deleteAsync(anyString());
        verify(target).clearUnit();
        verify(target).team(Team.get(255));
    }

    @Test
    @DisplayName("The action needs the same node as the set-team command")
    void teamSwitchNeedsSetTeamNode() {
        Player admin = player("admin", true);
        adminSession(admin).permissionSet = PermissionSet.compile(
                PermissionModelLoader.parse("""
                        schemaVersion = 1

                        [roles.admin]
                        weight = 50
                        permissions = ["mindustry.admin"]
                        """),
                GrantDocument.empty("admin"), "main", true, Instant.now());

        Player target = player("target", false);
        sessionFor(target);

        request(admin, target, Packets.AdminAction.switchTeam, Team.crux);

        verify(target, never()).clearUnit();
        verify(target, never()).team(any(Team.class));
    }

    @Test
    @DisplayName("A team switch without a team changes nothing")
    void teamSwitchWithoutTeamDoesNothing() {
        Player target = player("target", false);
        sessionFor(target);

        request(player("admin", true), target, Packets.AdminAction.switchTeam, null);

        verify(target, never()).clearUnit();
        verify(target, never()).team(any(Team.class));
    }

    private Session adminSession(Player admin) {
        return registry.get(admin.uuid());
    }

    @Test
    @DisplayName("The ban form lists only sanctions, newest first, at most five")
    void banHistoryKeepsTheLatestSanctions() {
        var rows = new java.util.ArrayList<org.xcore.plugin.model.AuditRecordSummary>();
        rows.add(new org.xcore.plugin.model.AuditRecordSummary("n", org.xcore.plugin.model.AuditAction.NOTE, "t", "a", "note", null, null, 9));
        rows.add(new org.xcore.plugin.model.AuditRecordSummary("u", org.xcore.plugin.model.AuditAction.UNBAN, "t", "a", "appeal", null, null, 8));
        for (int i = 0; i < 6; i++) {
            rows.add(new org.xcore.plugin.model.AuditRecordSummary("b" + i, org.xcore.plugin.model.AuditAction.BAN, "t", "Admin", "grief " + i, 86_400_000L, null, 7 - i));
        }

        var history = AdminRequestHandler.sanctions(rows);

        org.assertj.core.api.Assertions.assertThat(history).hasSize(5);
        org.assertj.core.api.Assertions.assertThat(history.get(0).reason).isEqualTo("grief 0");
        org.assertj.core.api.Assertions.assertThat(history.get(0).action).isEqualTo("BAN");
        org.assertj.core.api.Assertions.assertThat(history.get(0).duration).isEqualTo(86_400_000L);
    }
}
