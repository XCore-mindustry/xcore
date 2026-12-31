package org.xcore.plugin.service;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Player;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.MainThreadDispatcher;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.permission.StaffEnrollments;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static com.ospx.flubundle.Bundle.args;

/**
 * Sets the first staff password of an account in a text window, once the console has invited the
 * player's connection with {@code perm user <player> enroll}; see {@link StaffEnrollments}.
 * Game thread, apart from the hashing.
 */
@Singleton
@RequiredArgsConstructor
public class StaffPasswordSetup {
    /** {@code /login <password>} has to fit into a chat message. */
    private static final int MAX_PASSWORD_LENGTH = 64;

    private final StaffEnrollments enrollments;
    private final AdminAuthService adminAuthService;
    private final SessionService sessionService;
    private final StorageExecutor storageExecutor;
    private final MainThreadDispatcher mainThread;
    private final MenuService menuService;

    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

    /** Invites the player's current connection and opens the window on it. */
    public void invite(Session session) {
        enrollments.invite(session.player);
        session.locale().send("commands-staff-setup-invite", args("minutes", StaffEnrollments.TTL.toMinutes()));
        open(session);
    }

    /** Opens the window, or says why this connection may not set a password. */
    public void open(Session session) {
        String refusal = refusal(session);
        if (refusal != null) {
            session.locale().send(refusal, args());
            return;
        }
        menuService.openTextPrompt(session,
                session.locale().t("commands-staff-setup-title"),
                session.locale().t("commands-staff-setup-content", args("min", AdminAuthService.MIN_PASSWORD_LENGTH)),
                MAX_PASSWORD_LENGTH, "", false,
                text -> submit(session, text), null);
    }

    private void submit(Session session, String text) {
        // A phone keyboard likes to leave a space after the last word.
        String password = text.strip();
        String problem = passwordProblem(password);
        if (problem != null) {
            session.locale().send(problem, args());
            open(session);
            return;
        }
        String refusal = refusal(session);
        if (refusal != null) {
            session.locale().send(refusal, args());
            return;
        }
        String uuid = session.player.uuid();
        if (!inFlight.add(uuid)) {
            session.locale().send("commands-login-already-processing", args());
            return;
        }

        session.locale().send("commands-login-verifying", args());
        // As in /login: BCrypt runs on a storage thread against a detached copy.
        PlayerData snapshot = PlayerData.builder().uuid(uuid).build();
        try {
            storageExecutor.supply(() -> adminAuthService.createPassword(snapshot, password))
                    .whenComplete((result, error) -> mainThread.execute(() -> {
                        try {
                            finish(session, snapshot, result, error);
                        } finally {
                            inFlight.remove(uuid);
                        }
                    }));
        } catch (RuntimeException e) {
            inFlight.remove(uuid);
            PLog.err("Failed to dispatch staff setup for @: @", session.player.plainName(), e.getMessage());
            session.locale().send("error-processing-request", args());
        }
    }

    private void finish(Session session, PlayerData snapshot,
                        AdminAuthService.PasswordVerificationResult result, Throwable error) {
        Player player = session.player;
        if (!Async.isPlayerOnline(player)) return;
        if (error != null) {
            PLog.err("Error setting the staff password of @: @", player.plainName(), error.getMessage());
            session.locale().send("error-processing-request", args());
            return;
        }
        // The role, the password or the invitation may have changed while hashing; the invitation
        // is spent here, once, and only if it is still this connection's.
        String refusal = refusal(session);
        if (refusal == null && !enrollments.consume(player)) refusal = "commands-staff-setup-no-invite";
        if (refusal != null) {
            session.locale().send(refusal, args());
            return;
        }
        session.data.password = snapshot.password;
        storageExecutor.supply(() -> sessionService.persistData(session.data));
        adminAuthService.grantAdmin(player, session);
        session.locale().send(result.messageKey(), args());
    }

    /** Why this connection may not set a password, as a message key, or null when it may. */
    private String refusal(Session session) {
        if (session.data == null) return "error-processing-request";
        if (!adminAuthService.mayLogInAsStaff(session.data)) return "commands-login-request-approval-discord";
        if (AdminAuthService.hasPassword(session.data)) return "commands-staff-setup-has-password";
        if (!enrollments.pending(session.player)) return "commands-staff-setup-no-invite";
        return null;
    }

    private static String passwordProblem(String password) {
        if (password.length() < AdminAuthService.MIN_PASSWORD_LENGTH) return "error-admin-password-too-short";
        // /login takes one word, so a password with a space could never be typed there.
        if (password.chars().anyMatch(Character::isWhitespace)) return "commands-staff-setup-password-spaces";
        return null;
    }
}
