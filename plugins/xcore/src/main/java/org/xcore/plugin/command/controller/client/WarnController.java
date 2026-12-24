package org.xcore.plugin.command.controller.client;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.incendo.cloud.annotation.specifier.Greedy;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.incendo.cloud.annotations.Default;
import org.incendo.cloud.annotations.Permission;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.command.controller.CloudClientController;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.WarnData;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.permission.PermissionService;
import org.xcore.plugin.permission.TargetHierarchy;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.service.moderation.warn.IssuedWarn;
import org.xcore.plugin.service.moderation.warn.WarnEscalation;
import org.xcore.plugin.service.moderation.warn.WarnNotifier;
import org.xcore.plugin.service.moderation.warn.WarnOrder;
import org.xcore.plugin.service.moderation.warn.WarnService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.util.List;
import java.util.Locale;

import static com.ospx.flubundle.Bundle.args;

/** {@code /warn}, {@code /unwarn} and {@code /warns}. */
@Singleton
@RequiredArgsConstructor
public class WarnController implements CloudClientController {
    private final WarnService warns;
    private final SanctionCommands commands;
    private final SessionService sessionService;
    private final PermissionService permissions;
    private final TargetHierarchy hierarchy;
    private final Async async;

    @Permission(PermissionNodes.MODERATION_WARN)
    @Command("warn <target> <reason>")
    public void warn(XCoreSender sender, @Argument("target") String target, @Argument("reason") @Greedy String reason) {
        Session session = activeSession(sender);
        if (session == null) return;

        var order = WarnOrder.command(ModerationActor.of(sender.actor()), reason);
        commands.guarded(session, target, PermissionNodes.MODERATION_WARN, player ->
                commands.reply(session.locale(), warns.warn(() -> player, order), issued -> confirm(session.locale(), issued)));
    }

    @Permission(PermissionNodes.MODERATION_UNWARN)
    @Command("unwarn <warn>")
    public void unwarn(XCoreSender sender, @Argument("warn") String warn) {
        Session session = activeSession(sender);
        if (session == null) return;
        Localization local = session.locale();

        Integer warnId = WarnService.parseWarnId(warn);
        if (warnId == null) {
            local.send("commands-unwarn-invalid", args());
            return;
        }
        var actor = ModerationActor.of(sender.actor());
        hierarchy.whenAllowed(session, () -> {
            WarnData found = warns.find(warnId);
            return found == null ? null : found.uuid;
        }, PermissionNodes.MODERATION_UNWARN, () -> async.onMain(warns.revoke(warnId, actor), (result, error) -> {
            if (error != null) {
                PLog.err("unwarn W-" + warnId + " failed", error);
                local.send("error-processing-request", args());
            } else if (result.isSuccess()) {
                var revoked = result.getData().orElseThrow();
                local.send("commands-unwarn-success", args(
                        "warn", "W-" + warnId, "nickname", revoked.warn().name, "active", revoked.activeWarns()));
            } else {
                local.send("commands-unwarn-not-found", args("warn", "W-" + warnId));
            }
        }), () -> local.send(TargetHierarchy.DENIED_KEY, args()));
    }

    /** Everybody can read their own warns; somebody else's take the node to give one. */
    @Command("warns [target]")
    public void warns(XCoreSender sender, @Argument("target") @Default("") String target) {
        Session session = activeSession(sender);
        if (session == null) return;
        Localization local = session.locale();

        if (target.isBlank()) {
            list(session, session.data.uuid, session.data.nickname);
        } else if (!permissions.has(session, PermissionNodes.MODERATION_WARN)) {
            local.send("commands-warns-own-only", args());
        } else {
            commands.guarded(session, target, PermissionNodes.MODERATION_WARN, player -> {
                if (player == null) {
                    local.send("error-player-not-found", args());
                } else {
                    list(session, player.uuid, player.nickname);
                }
            });
        }
    }

    private void list(Session session, String uuid, String nickname) {
        Localization local = session.locale();
        async.onMain(warns.active(uuid), (found, error) -> {
            if (error != null) {
                PLog.err("Could not list the warns of " + uuid, error);
                local.send("error-processing-request", args());
            } else {
                show(local, nickname, found);
            }
        });
    }

    private static void show(Localization local, String nickname, List<WarnData> found) {
        local.send("commands-warns-header", args("nickname", nickname, "count", found.size()));
        found.forEach(warn -> local.send("commands-warns-line", WarnNotifier.noticeArgs(warn)));
    }

    private static void confirm(Localization local, IssuedWarn issued) {
        local.send("commands-warn-success", args(
                "warn", "W-" + issued.warn().warnId, "nickname", issued.warn().name, "active", issued.activeWarns()));
        WarnEscalation escalation = issued.escalation();
        if (escalation != null) {
            local.send("commands-warn-escalation", args(
                    "punishment", escalation.punishment().name().toLowerCase(Locale.ROOT),
                    "outcome", escalation.outcome().name().toLowerCase(Locale.ROOT)));
        }
    }

    private Session activeSession(XCoreSender sender) {
        Session session = resolveSession(sender, sessionService);
        return session != null && session.data != null ? session : null;
    }
}
