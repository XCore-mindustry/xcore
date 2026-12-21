package admintools.auth;

import admintools.auth.AuthSnapshot.Mode;
import admintools.client.ClientSession;
import admintools.client.Deadline;
import arc.Settings;
import org.xcore.protocol.packet.auth.AuthLoginPacket;
import org.xcore.protocol.packet.auth.AuthLogoutPacket;
import org.xcore.protocol.packet.auth.AuthResultPacket;
import org.xcore.protocol.packet.auth.AuthStatusPacket;
import org.xcore.protocol.packet.auth.AuthTokenLoginPacket;
import org.xcore.protocol.packet.auth.DiscordLinkInfoPacket;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Game-thread authentication state. Requests live independently of the currently visible modal.
 * Every wait is a session deadline, so a reset cancels them all.
 */
public final class AuthManager implements ClientSession.Part {
    public static final int MIN_PASSWORD_LENGTH = 8;
    private static final long TIMEOUT_MS = 10_000;
    private final ClientSession connection;
    private final AuthPreferences preferences;
    private final BooleanSupplier runtimeAdmin;
    private final Consumer<String> notice;
    private Consumer<AuthSnapshot> listener;
    private boolean known, linked, mayLogin, passwordSet, admin, autoAttempted;
    private long revision;
    private String username = "";
    private String error;
    private int requestId;
    private Login pending;
    private Deadline loginTimer, linkTimer, statusTimer, countdown;
    private long expiresAt;
    private long remaining;
    private String code;

    private record Login(int id, boolean remember, boolean auto) {}

    public AuthManager(ClientSession connection, Settings settings,
                       BooleanSupplier runtimeAdmin, Consumer<String> notice) {
        this.connection = connection;
        this.preferences = new AuthPreferences(settings);
        this.runtimeAdmin = runtimeAdmin;
        this.notice = notice;
    }

    public void observe(Consumer<AuthSnapshot> listener) {
        this.listener = listener;
    }

    @Override
    public void reset(boolean server) {
        if (server) {
            autoAttempted = false;
            revision = 0;
        }
        known = linked = mayLogin = passwordSet = admin = false;
        username = "";
        error = null;
        pending = null;
        loginTimer = Deadline.cancel(loginTimer);
        statusTimer = Deadline.cancel(statusTimer);
        clearCode();
        changed();
    }

    @Override
    public void loaded() {
        requestStatus();
    }

    public boolean autoLogin() {
        return preferences.autoLogin();
    }

    public void autoLogin(boolean value) {
        preferences.autoLogin(value);
    }

    public Mode mode() {
        if (!connection.active()) return Mode.OFFLINE;
        if (pending != null) return Mode.SENDING;
        if (admin || runtimeAdmin.getAsBoolean()) return Mode.ADMIN;
        if (!known) return Mode.WAITING;
        // hasDiscordAdmin is the legacy wire name for the server's staff-login grant.
        if (mayLogin) return Mode.LOGIN;
        if (linked) return Mode.NO_ROLE;
        if (code != null) return Mode.CODE;
        return linkTimer == null ? Mode.UNLINKED : Mode.REQUESTING_CODE;
    }

    public AuthSnapshot snapshot() {
        return new AuthSnapshot(mode(), username, passwordSet, connection.trusted(),
                connection.trusted() && preferences.remembered(), autoLogin(), code, remaining, error);
    }

    private void changed() {
        if (listener != null) listener.accept(snapshot());
    }

    public void requestStatus() {
        if (!connection.active()) return;
        if (!known) {
            Deadline.cancel(statusTimer);
            statusTimer = connection.after(TIMEOUT_MS, this::timeout);
            error = null;
            changed();
        }
        connection.send("adm_auth_status_req", "");
    }

    public void status(AuthStatusPacket packet) {
        if (!connection.active() || packet.revision < revision) return;
        if (!known || linked != packet.isDiscordLinked || mayLogin != packet.hasDiscordAdmin) error = null;
        known = true;
        statusTimer = Deadline.cancel(statusTimer);
        revision = packet.revision;
        linked = packet.isDiscordLinked;
        username = packet.discordUsername == null ? "" : packet.discordUsername;
        mayLogin = packet.hasDiscordAdmin;
        passwordSet = packet.hasPassword;
        admin = packet.isAdmin;
        if (linked || mayLogin) clearCode();
        if (!autoAttempted && connection.trusted() && linked && mode() == Mode.LOGIN
                && preferences.autoLogin() && preferences.remembered()) {
            autoAttempted = true;
            String token = preferences.token();
            if (token.isEmpty()) {
                login(preferences.legacyPassword(), true, true);
            } else {
                int id = beginLogin(true, true);
                connection.send("adm_auth_token_login", AuthWire.write(new AuthTokenLoginPacket(id, token)));
            }
        } else {
            changed();
        }
    }

    public void login(String password, boolean remember, boolean auto) {
        if (mode() != Mode.LOGIN) return;
        autoAttempted = true;
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            error = "pass_too_short";
            changed();
            return;
        }
        boolean save = connection.trusted() && remember;
        int id = beginLogin(save, auto);
        connection.send("adm_auth_login", AuthWire.write(new AuthLoginPacket(id, password, save)));
    }

    private int beginLogin(boolean remember, boolean auto) {
        pending = new Login(++requestId, remember, auto);
        Deadline.cancel(loginTimer);
        loginTimer = connection.after(TIMEOUT_MS, this::timeout);
        error = null;
        changed();
        return requestId;
    }

    public void result(AuthResultPacket packet) {
        if (!connection.active() || pending == null || pending.id != packet.requestId) return;
        Login request = pending;
        pending = null;
        loginTimer = Deadline.cancel(loginTimer);
        String status = packet.status == null ? "" : packet.status;
        if (status.equals("SUCCESS") || status.equals("PASSWORD_CREATED")) {
            if (connection.trusted()) preferences.success(request.remember, request.auto, packet.token);
            passwordSet = true;
            admin = true;
            error = null;
            notice.accept("success");
        } else {
            if ("TOKEN_INVALID".equals(status) && connection.trusted()) preferences.clear();
            error = switch (status) {
                case "TOKEN_INVALID" -> "token_invalid";
                case "WRONG_PASSWORD" -> "wrong_password";
                case "PASSWORD_TOO_SHORT" -> "pass_too_short";
                case "DISCORD_APPROVAL_REQUIRED" -> "no_discord_role";
                case "SETUP_REQUIRED" -> "setup_required";
                case "RATE_LIMITED" -> "rate_limited";
                default -> "failed";
            };
            if (listener == null) notice.accept(error);
        }
        changed();
    }

    public void logout() {
        if (mode() != Mode.ADMIN) return;
        autoAttempted = true;
        var packet = new AuthLogoutPacket(connection.trusted() ? preferences.token() : "");
        connection.send("adm_auth_logout", AuthWire.write(packet));
        if (connection.trusted()) preferences.clear();
        admin = false;
        error = null;
        notice.accept("logged_out");
        changed();
    }

    public void requestLink() {
        if (mode() != Mode.UNLINKED) return;
        linkTimer = connection.after(TIMEOUT_MS, this::timeout);
        error = null;
        changed();
        connection.send("adm_discord_link_req", "");
    }

    public void linkInfo(DiscordLinkInfoPacket packet) {
        if (mode() != Mode.REQUESTING_CODE) return;
        linkTimer = Deadline.cancel(linkTimer);
        if (packet.success && packet.code != null && !packet.code.isEmpty() && packet.code.length() <= 128
                && packet.expiresAt > connection.now()) {
            code = packet.code;
            expiresAt = packet.expiresAt;
            remaining = secondsLeft();
            schedule();
        } else {
            error = "link_failed";
        }
        changed();
    }

    public void cancelLink() {
        clearCode();
        changed();
    }

    private void clearCode() {
        code = null;
        expiresAt = remaining = 0;
        linkTimer = Deadline.cancel(linkTimer);
        countdown = Deadline.cancel(countdown);
    }

    private long secondsLeft() {
        long delta = expiresAt - connection.now();
        return delta <= 0 ? 0 : 1 + (delta - 1) / 1000;
    }

    /**
     * Expires a code whose time ran out since the last tick, so nothing copies a dead code. The code's own expiry
     * decides: the countdown's next step can fall a moment after it.
     */
    public void catchUp() {
        if (countdown == null || countdown.over()) return;
        if (secondsLeft() == 0) count();
    }

    /** A visible countdown only redraws when its second changes. */
    private void schedule() {
        countdown = connection.after(expiresAt - (remaining - 1) * 1000 - connection.now(), this::count);
    }

    private void count() {
        remaining = secondsLeft();
        if (remaining == 0) {
            clearCode();
            error = "code_expired";
        } else {
            schedule();
        }
        changed();
    }

    /** Any unanswered request ends every wait, as the window shows one state at a time. */
    private void timeout() {
        pending = null;
        loginTimer = Deadline.cancel(loginTimer);
        linkTimer = Deadline.cancel(linkTimer);
        statusTimer = Deadline.cancel(statusTimer);
        error = "timeout";
        changed();
    }
}
