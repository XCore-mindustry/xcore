package org.xcore.plugin.service.moderation.warn;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Call;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.WarnDataRepository;
import org.xcore.plugin.model.WarnData;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.ospx.flubundle.Bundle.args;

/**
 * Shows a player the warns they have not seen: at once when they are on this server, otherwise at
 * their next join on any server. The store remembers which were shown, so each is shown once.
 */
@Singleton
@RequiredArgsConstructor
public class WarnNotifier {
    private final WarnDataRepository warns;
    private final SessionService sessions;
    private final Async async;

    /** Does nothing when the player is not on this server. Any thread. */
    public void show(String uuid) {
        async.main(() -> {
            Session session = sessions.getActive(uuid);
            if (session != null) show(session);
        });
    }

    /** Game thread, once the session is registered. */
    public void show(Session session) {
        String uuid = session.data.uuid;
        async.supply(() -> warns.claimUnseen(uuid)).thenMain((claimed, error) -> {
            if (error != null) {
                PLog.err("Could not read the unseen warns of " + uuid, error);
            } else if (sessions.getActive(uuid) == session && Async.isPlayerOnline(session.player)) {
                claimed.forEach(warn -> display(session, warn));
            } else if (!claimed.isEmpty()) {
                async.run(() -> warns.markUnseen(List.copyOf(claimed)));
            }
        });
    }

    /** In the chat, where it stays, and in a dialog, which cannot be missed. */
    private static void display(Session session, WarnData warn) {
        var args = noticeArgs(warn);
        session.locale().send("warn-notice", args);
        if (session.player.con != null) {
            Call.infoMessage(session.player.con, session.locale().t("warn-notice", args));
        }
    }

    /** The bundle arguments that describe a warn; {@code duration} is how long it still counts. */
    public static Map<String, Object> noticeArgs(WarnData warn) {
        return args(
                "warn", "W-" + warn.warnId,
                "adminName", warn.adminName,
                "reason", warn.reason,
                "duration", Math.max(0, Duration.between(Instant.now(), warn.expireDate).toSeconds()));
    }
}
