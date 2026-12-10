package org.xcore.plugin.command.controller.client;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Player;
import org.incendo.cloud.annotation.specifier.Greedy;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.incendo.cloud.annotations.Default;
import org.incendo.cloud.annotations.Permission;

import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.cloud.annotation.DefaultUnit;
import org.xcore.plugin.command.controller.CloudClientController;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.permission.TargetHierarchy;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.service.SecurityService;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.service.moderation.ModerationResult;
import org.xcore.plugin.service.moderation.ModerationService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.menu.AuditHistoryMenu;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static com.ospx.flubundle.Bundle.args;

@Singleton
@RequiredArgsConstructor
public class ModerationController implements CloudClientController {

    private final ModerationService moderationService;
    private final FindService find;
    private final SessionService sessionService;
    private final AuditHistoryMenu auditHistoryMenu;
    private final TargetHierarchy hierarchy;
    private final Async async;

    @Permission(PermissionNodes.MODERATION_BAN)
    @Command("ban <target> <period> [reason]")
    public void ban(XCoreSender sender,
                    @Argument("target") String target,
                    @Argument("period") @DefaultUnit(TimeUnit.DAYS) Duration period,
                    @Argument("reason") @Greedy String reason) {

        Session session = resolveActiveSession(sender);
        if (session == null) return;
        Localization local = session.locale();

        var actor = ModerationActor.of(sender.actor());
        guarded(session, target, PermissionNodes.MODERATION_BAN, data -> reply(local,
                moderationService.ban(() -> data, actor, reason, period, true),
                ban -> local.send("commands-ban-success", args("nickname", ban.name))));
    }

    @Permission(PermissionNodes.MODERATION_UNBAN)
    @Command("unban <target>")
    public void unban(XCoreSender sender, @Argument("target") String target) {
        Session session = resolveActiveSession(sender);
        if (session == null) return;
        Localization local = session.locale();

        var actor = ModerationActor.of(sender.actor());
        guarded(session, target, PermissionNodes.MODERATION_UNBAN, data -> reply(local,
                moderationService.unban(() -> data, actor),
                pData -> local.send("commands-unban-success", args(
                        "nickname", pData.nickname,
                        "pid", pData.pid
                ))));
    }

    /**
     * Lifts only the IP of one ban: the banned account stays banned by UUID, and other players
     * on that address (a shared or mobile IP) can join again.
     */
    @Permission(PermissionNodes.MODERATION_UNBAN)
    @Command("unbanip <ban>")
    public void unbanIp(XCoreSender sender, @Argument("ban") String ban) {
        Session session = resolveActiveSession(sender);
        if (session == null) return;
        Localization local = session.locale();

        Integer banId = ModerationService.parseBanId(ban);
        if (banId == null) {
            local.send("commands-unbanip-invalid", args());
            return;
        }

        var actor = ModerationActor.of(sender.actor());
        hierarchy.whenAllowed(session, () -> {
            var found = moderationService.findBan(banId);
            return found == null || found.uuid == null || found.uuid.isBlank() ? null : found.uuid;
        }, PermissionNodes.MODERATION_UNBAN, () -> async.onMain(moderationService.releaseBanIp(banId, actor), (result, error) -> {
            if (error != null) {
                PLog.err("unbanip B-" + banId + " failed", error);
                local.send("error-processing-request", args());
                return;
            }
            if (result.isSuccess()) {
                var release = result.getData().get();
                var released = release.ban();
                local.send("commands-unbanip-success", args(
                        "banId", banId,
                        "nickname", released.name,
                        "pid", PlayerPids.isAssigned(released.pid) ? released.pid : "-"
                ));
                if (!release.otherBanIds().isEmpty()) {
                    local.send("commands-unbanip-still-banned",
                            args("bans", ModerationService.banList(release.otherBanIds())));
                }
                return;
            }
            String key = switch (result.getMessage().orElse("")) {
                case ModerationService.BAN_NOT_FOUND_MESSAGE -> "commands-unbanip-not-found";
                case ModerationService.BAN_HAS_NO_IP_MESSAGE -> "commands-unbanip-no-ip";
                case ModerationService.BAN_HAS_NO_UUID_MESSAGE -> "commands-unbanip-no-uuid";
                default -> "error-processing-request";
            };
            local.send(key, args("banId", banId));
        }), () -> local.send(TargetHierarchy.DENIED_KEY, args()));
    }

    @Permission(PermissionNodes.MODERATION_MUTE)
    @Command("mute <target> <period> [reason]")
    public void mute(XCoreSender sender,
                     @Argument("target") String target,
                     @Argument("period") @DefaultUnit(TimeUnit.HOURS) Duration period,
                     @Argument("reason") @Greedy String reason) {
        Session session = resolveActiveSession(sender);
        if (session == null) return;
        Localization local = session.locale();

        var actor = ModerationActor.of(sender.actor());
        guarded(session, target, PermissionNodes.MODERATION_MUTE, data -> reply(local,
                moderationService.mute(() -> data, actor, reason, period), mute -> {
                    local.send("commands-mute-success", args("nickname", mute.name));

                    Player p = find.playerByUuid(mute.uuid);
                    if (p != null) {
                        Session s = sessionService.get(p.uuid());
                        if (s != null) {
                            s.locale().send("you-are-muted-by", SecurityService.muteMessageArgs(sender.player().coloredName(), mute.reason, period));
                        }
                    }
                }));
    }

    @Permission(PermissionNodes.MODERATION_UNMUTE)
    @Command("unmute <target>")
    public void unmute(XCoreSender sender, @Argument("target") String target) {
        Session session = resolveActiveSession(sender);
        if (session == null) return;
        Localization local = session.locale();

        var actor = ModerationActor.of(sender.actor());
        guarded(session, target, PermissionNodes.MODERATION_UNMUTE, data -> reply(local,
                moderationService.unmute(() -> data, actor),
                pData -> local.send("commands-unmute-success", args("nickname", pData.nickname))));
    }

    @Permission(PermissionNodes.MODERATION_AUDIT_OTHERS)
    @Command("audit [target]")
    public void audit(XCoreSender sender, @Argument("target") @Default("") String target) {
        Session session = resolveActiveSession(sender);
        if (session == null) return;
        Localization local = session.locale();

        if (target.isBlank()) {
            auditHistoryMenu.history(session.data.uuid, session.data);
            return;
        }

        async.onMain(sessionService.resolvePlayerDataAsync(target), (targetData, error) -> {
            if (sessionService.get(session.data.uuid) != session) return;
            if (error != null) {
                PLog.err("audit lookup of '" + target + "' failed", error);
                local.send("error-processing-request", args());
            } else if (targetData == null) {
                local.send("error-player-not-found", args());
            } else {
                auditHistoryMenu.history(session.data.uuid, targetData);
            }
        });
    }

    /** Resolves once, so the action uses the same player the hierarchy authorized. */
    private void guarded(Session actor, String target, String node, Consumer<PlayerData> action) {
        async.onMain(sessionService.resolvePlayerDataAsync(target), (data, error) -> {
            if (sessionService.get(actor.data.uuid) != actor) return;
            if (error != null) {
                PLog.err("Moderation lookup of '" + target + "' failed", error);
                actor.locale().send("error-processing-request", args());
                return;
            }
            hierarchy.whenAllowed(actor, () -> data == null ? null : data.uuid, node,
                    () -> action.accept(data), () -> actor.locale().send(TargetHierarchy.DENIED_KEY, args()));
        });
    }

    private Session resolveActiveSession(XCoreSender sender) {
        Session session = resolveSession(sender, sessionService);
        return (session != null && session.data != null) ? session : null;
    }

    /** Back on the game thread, tells the actor how the action went. */
    private <T> void reply(Localization local, CompletableFuture<ModerationResult<T>> action, Consumer<T> onSuccess) {
        async.onMain(action, (result, error) -> {
            if (error != null) {
                PLog.err("Moderation action failed", error);
                local.send("error-processing-request", args());
            } else if (result.isSuccess()) {
                onSuccess.accept(result.getData().get());
            } else if (ModerationService.PLAYER_NOT_FOUND_MESSAGE.equals(result.getMessage().orElse(null))) {
                local.send("error-player-not-found", args());
            } else {
                local.send("error-processing-request", args());
            }
        });
    }
}
