package admintools.auth;

import admintools.auth.AuthSnapshot.Mode;
import admintools.client.ClientSession;
import arc.Settings;
import org.xcore.protocol.packet.auth.AuthLoginPacket;
import org.xcore.protocol.packet.auth.AuthLogoutPacket;
import org.xcore.protocol.packet.auth.AuthResultPacket;
import org.xcore.protocol.packet.auth.AuthStatusPacket;
import org.xcore.protocol.packet.auth.AuthTokenLoginPacket;
import org.xcore.protocol.packet.auth.DiscordLinkInfoPacket;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/** Game-thread authentication state. Requests live independently of the currently visible modal. */
public final class AuthManager {
    public static final int MIN_PASSWORD_LENGTH = 8;
    private static final long TIMEOUT_MS = 10_000;
    private final ClientSession connection;
    private final AuthPreferences preferences;
    private final LongSupplier now;
    private final BooleanSupplier runtimeAdmin;
    private final Consumer<String> notice;
    private Consumer<AuthSnapshot> listener;
    private boolean known, linked, mayLogin, passwordSet, admin, autoAttempted;
    private long revision;
    private String username = "";
    private String error;
    private int requestId;
    private Login pending;
    private long linkDeadline;
    private long statusDeadline;
    private long expiresAt;
    private long remaining;
    private String code;

    private record Login(int id, long deadline, boolean remember, boolean auto) {}

    public AuthManager(ClientSession connection, Settings settings, LongSupplier now,
                       BooleanSupplier runtimeAdmin, Consumer<String> notice) {
        this.connection = connection;
        this.preferences = new AuthPreferences(settings);
        this.now = now;
        this.runtimeAdmin = runtimeAdmin;
        this.notice = notice;
    }

    public void observe(Consumer<AuthSnapshot> listener) {
        this.listener = listener;
    }

    public void reset(boolean newConnection) {
        if (newConnection) {
            autoAttempted = false;
            revision = 0;
        }
        known = linked = mayLogin = passwordSet = admin = false;
        username = "";
        error = null;
        pending = null;
        statusDeadline = 0;
        clearCode();
        changed();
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
        return linkDeadline == 0 ? Mode.UNLINKED : Mode.REQUESTING_CODE;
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
            statusDeadline = now.getAsLong() + TIMEOUT_MS;
            error = null;
            changed();
        }
        connection.send("adm_auth_status_req", "");
    }

    public void status(AuthStatusPacket packet) {
        if (!connection.active() || packet.revision < revision) return;
        if (!known || linked != packet.isDiscordLinked || mayLogin != packet.hasDiscordAdmin) error = null;
        known = true;
        statusDeadline = 0;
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
        pending = new Login(++requestId, now.getAsLong() + TIMEOUT_MS, remember, auto);
        error = null;
        changed();
        return requestId;
    }

    public void result(AuthResultPacket packet) {
        if (!connection.active() || pending == null || pending.id != packet.requestId) return;
        Login request = pending;
        pending = null;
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
        linkDeadline = now.getAsLong() + TIMEOUT_MS;
        error = null;
        changed();
        connection.send("adm_discord_link_req", "");
    }

    public void linkInfo(DiscordLinkInfoPacket packet) {
        if (mode() != Mode.REQUESTING_CODE) return;
        linkDeadline = 0;
        if (packet.success && packet.code != null && !packet.code.isEmpty() && packet.code.length() <= 128
                && packet.expiresAt > now.getAsLong()) {
            code = packet.code;
            expiresAt = packet.expiresAt;
            remaining = secondsLeft();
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
        expiresAt = remaining = linkDeadline = 0;
    }

    private long secondsLeft() {
        long delta = expiresAt - now.getAsLong();
        return delta <= 0 ? 0 : 1 + (delta - 1) / 1000;
    }

    /** No scheduled callback survives reset. A visible countdown only redraws when its second changes. */
    public void tick() {
        if (pending == null && linkDeadline == 0 && statusDeadline == 0 && code == null) return;
        long time = now.getAsLong();
        if ((pending != null && time >= pending.deadline) || (linkDeadline != 0 && time >= linkDeadline)
                || (statusDeadline != 0 && time >= statusDeadline)) {
            pending = null;
            statusDeadline = linkDeadline = 0;
            error = "timeout";
            changed();
        } else if (code != null && remaining != secondsLeft()) {
            remaining = secondsLeft();
            if (remaining == 0) {
                clearCode();
                error = "code_expired";
            }
            changed();
        }
    }
}
