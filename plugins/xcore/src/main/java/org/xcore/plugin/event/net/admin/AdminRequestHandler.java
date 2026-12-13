package org.xcore.plugin.event.net.admin;

import arc.Events;
import arc.util.Log;
import com.google.gson.Gson;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.game.Team;
import mindustry.gen.AdminRequestCallPacket;
import mindustry.gen.Call;
import mindustry.gen.Player;
import mindustry.net.Administration.TraceInfo;
import mindustry.net.NetConnection;
import mindustry.net.Packets;
import org.xcore.plugin.permission.Actor;
import org.xcore.plugin.integration.AdminModIntegration;
import org.xcore.plugin.model.BanRequestData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.permission.PermissionService;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.service.moderation.ModerationService;
import org.xcore.plugin.session.ObserverService;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.menu.BanMenu;

import org.xcore.plugin.concurrent.Async;

import static com.ospx.flubundle.Bundle.args;

@Singleton
public class AdminRequestHandler {

    private final SessionService sessionService;
    private final ObserverService observerService;
    private final BanMenu banMenu;
    private final AdminModIntegration adminModIntegration;
    private final Gson rawGson;
    private final PermissionService permissions;
    private final ModerationService moderationService;
    private final Async async;

    @Inject
    public AdminRequestHandler(SessionService sessionService,
                               ObserverService observerService,
                               BanMenu banMenu,
                               AdminModIntegration adminModIntegration,
                               @Named("raw") Gson rawGson,
                               PermissionService permissions,
                               ModerationService moderationService,
                               Async async) {
        this.sessionService = sessionService;
        this.observerService = observerService;
        this.banMenu = banMenu;
        this.adminModIntegration = adminModIntegration;
        this.rawGson = rawGson;
        this.permissions = permissions;
        this.moderationService = moderationService;
        this.async = async;
    }

    /** The admin menu of the client needs {@link PermissionNodes#MINDUSTRY_ADMIN}; each of its actions also has a node of its own. */
    private static String nodeFor(Packets.AdminAction action) {
        return switch (action) {
            case kick -> PermissionNodes.MODERATION_KICK;
            case ban -> PermissionNodes.MODERATION_BAN;
            case trace -> PermissionNodes.PLAYERS_PRIVATE_INFO;
            case wave -> PermissionNodes.MINDUSTRY_ADMIN;
            case switchTeam -> PermissionNodes.ADMIN_SET_TEAM;
        };
    }

    public void handle(NetConnection con, AdminRequestCallPacket packet) {
        Player admin = con.player;
        Player target = packet.other;
        var action = packet.action;

        if (!permissions.has(admin, PermissionNodes.MINDUSTRY_ADMIN)
                || !permissions.canTarget(admin, target)
                || !permissions.has(admin, nodeFor(action))) {
            return;
        }

        Events.fire(new EventType.AdminRequestEvent(admin, target, action));

        switch (action) {
            case kick -> {
                var adminSession = sessionService.get(admin);
                var targetSession = sessionService.get(target);
                target.kick(Packets.KickReason.kick);
                moderationService.recordKick(target.uuid(),
                        targetSession != null && targetSession.data != null ? targetSession.data.pid : PlayerPids.NONE,
                        target.plainName(), ModerationActor.of(new Actor.PlayerActor(admin.uuid(), adminSession)));

                sessionService.broadcast("notification-admin-kick", args(
                        "admin", admin.coloredName(),
                        "target", target.coloredName()
                ));

                Log.info("@ kicked @ (@)", admin.plainName(), target.plainName(), target.uuid());
            }
            case ban -> {
                var adminSession = sessionService.get(admin);
                var targetSession = sessionService.get(target);
                if (adminSession == null || targetSession == null || targetSession.data == null) {
                    return;
                }

                if (adminSession.data.adminModVersion != null) {
                    target.kick(Packets.KickReason.banned);
                    adminModIntegration.holdVanillaBan(target.uuid());
                    String banJson = rawGson.toJson(new BanRequestData(targetSession.data.pid, target.coloredName()));
                    Call.clientPacketReliable(admin.con, "give_ban_data", banJson);
                } else {
                    banMenu.open(admin, target);
                }
            }
            case trace -> async.onMainForPlayer(admin, sessionService.getOrLoadFromDbAsync(target.uuid()), (requester, data) -> {
                if (!Async.isPlayerOnline(target)) return;
                var trace = new TraceInfo(
                        target.ip(),
                        String.valueOf(data == null ? -1 : data.pid),
                        target.locale(),
                        target.con.modclient,
                        target.con.mobile,
                        target.getInfo().timesJoined,
                        target.getInfo().timesKicked,
                        target.getInfo().ips.toArray(String.class),
                        target.getInfo().names.toArray(String.class)
                );

                Call.traceInfo(con, target, trace);
                Log.info("@ has requested trace info of @.", admin.plainName(), target.plainName());
            });
            case wave -> {
                Vars.logic.skipWave();
                sessionService.broadcast("notification-admin-wave-skip", args(
                        "admin", admin.coloredName()
                ));
                Log.info("@ has skipped the wave.", admin.plainName());
            }
            case switchTeam -> {
                if(!(packet.params instanceof Team team)) return;

                var targetSession = sessionService.get(target);
                if(targetSession == null || targetSession.player != target) return;

                observerService.changeTeam(target, team);
            }
        }
    }
}
