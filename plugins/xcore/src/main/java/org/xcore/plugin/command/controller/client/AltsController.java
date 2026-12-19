package org.xcore.plugin.command.controller.client;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.incendo.cloud.annotations.Flag;
import org.incendo.cloud.annotations.Permission;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.command.controller.CloudClientController;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.permission.PermissionService;
import org.xcore.plugin.permission.TargetHierarchy;
import org.xcore.plugin.security.alts.AltLookupService;
import org.xcore.plugin.security.alts.AltsFormat;
import org.xcore.plugin.security.alts.AltsSettings;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.time.Instant;

import static arc.util.Strings.stripColors;
import static com.ospx.flubundle.Bundle.args;

/** {@code /alts}: the accounts linked to a player, for staff who may act on that player. */
@Singleton
@RequiredArgsConstructor
public class AltsController implements CloudClientController {
    private final AltsSettings settings;
    private final AltLookupService lookup;
    private final FindService find;
    private final SessionService sessionService;
    private final TargetHierarchy hierarchy;
    private final PermissionService permissions;
    private final Async async;

    @Permission(PermissionNodes.MODERATION_ALTS)
    @Command("alts <target>")
    public void alts(XCoreSender sender, @Argument("target") String target,
                     @Flag("all") boolean all) {
        Session session = resolveSession(sender, sessionService);
        if (session == null || session.data == null) return;
        Localization local = session.locale();
        if (!settings.enabled()) {
            local.send("alts-disabled", args());
            return;
        }
        var viewer = new AltLookupService.Viewer("player", session.data.uuid, null, "game", null);
        async.onMain(find.resolvePlayerDataAsync(target), (subject, error) -> {
            if (sessionService.get(session.data.uuid) != session) return;
            if (error != null) {
                PLog.err("Alts lookup of '" + target + "' failed", error);
                local.send("error-processing-request", args());
                return;
            }
            if (subject == null) {
                local.send("error-player-not-found", args());
                return;
            }
            hierarchy.whenAllowed(session, subject.uuid, PermissionNodes.MODERATION_ALTS, () -> {
                // A rank can be taken away while the target is being resolved or the lookup runs.
                if (!stillAllowed(session)) return;
                async.supply(() -> lookup.lookup(subject, all, viewer, settings.server(), Instant.now()))
                        .thenMain((report, failure) -> {
                            if (!stillAllowed(session)) return;
                            if (failure != null) {
                                PLog.err("Alts lookup failed", failure);
                                local.send("error-processing-request", args());
                                return;
                            }
                            show(local, report);
                        });
            }, () -> local.send(TargetHierarchy.DENIED_KEY, args()));
        });
    }

    private boolean stillAllowed(Session session) {
        return sessionService.get(session.data.uuid) == session
                && permissions.has(session, PermissionNodes.MODERATION_ALTS);
    }

    private static void show(Localization local, AltLookupService.Report report) {
        var subject = report.subject();
        local.send("alts-header", args(
                "name", stripColors(subject.nickname),
                "pid", PlayerPids.isAssigned(subject.pid) ? subject.pid : "-",
                "count", report.entries().size()));
        Instant now = Instant.now();
        for (var entry : report.entries()) local.send("alts-line", AltsFormat.line(entry, now));
        if (report.sharedIpsSkipped() > 0) local.send("alts-shared-skipped", args("count", report.sharedIpsSkipped()));
        if (report.truncated()) local.send("alts-truncated", args());
    }
}
