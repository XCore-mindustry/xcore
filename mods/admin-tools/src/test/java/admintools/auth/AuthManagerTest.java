package admintools.auth;

import admintools.auth.AuthSnapshot.Mode;
import admintools.client.ClientSession;
import arc.Settings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xcore.protocol.packet.auth.AuthLoginPacket;
import org.xcore.protocol.packet.auth.AuthResultPacket;
import org.xcore.protocol.packet.auth.AuthStatusPacket;
import org.xcore.protocol.packet.auth.DiscordLinkInfoPacket;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AuthManagerTest {
    private static final String TOKEN = "admintools-auth-token";
    private static final String LEGACY = "admintools-auth-password";
    private final Settings settings = new Settings() {
        @Override public void saveValues() {}
    };
    private final List<String> methods = new ArrayList<>();
    private final List<String> payloads = new ArrayList<>();
    private long now = 10_000;
    /** How far the clock moves on each read, for a clock that runs while code executes. */
    private long drift;
    private final ClientSession connection = new ClientSession("2.2", () -> true, (name, json) -> {
        methods.add(name);
        payloads.add(json);
    }, Runnable::run, () -> now += drift);
    private boolean admin;
    private final AuthManager auth = new AuthManager(connection, settings, () -> admin, key -> {});
    private final AuthStatusPacket linked = new AuthStatusPacket(true, "user", true, true, false, 2);
    private final AuthStatusPacket unlinked = new AuthStatusPacket(false, "", false, false, false, 1);

    @BeforeEach
    void connect() {
        arc.Core.settings = new arc.mock.MockSettings();
        connection.connect(ClientSession.HOST, 7002);
        connection.begin();
        methods.clear();
        payloads.clear();
    }

    @Test
    void neverRequestsALinkBeforeStatusOrAcceptsAnOlderRevision() {
        assertEquals(Mode.WAITING, auth.mode());
        auth.requestLink();
        assertTrue(methods.isEmpty());
        auth.requestStatus();
        now += 10_000;
        connection.tick();
        assertEquals("timeout", auth.snapshot().error());
        auth.status(linked);
        auth.status(unlinked);
        assertEquals(Mode.LOGIN, auth.mode());
        assertNull(auth.snapshot().error());
        auth.reset(true);
        auth.status(unlinked);
        assertEquals(Mode.UNLINKED, auth.mode());
    }

    @Test
    void waitsForStaffRoleAndAutologinsWithTokenAtMostOnceEvenAfterInvalidResult() {
        settings.put(TOKEN, "example-token");
        settings.put(LEGACY, "example-legacy");
        auth.status(unlinked);
        auth.status(new AuthStatusPacket(true, "user", false, true, false, 1));
        assertEquals(Mode.NO_ROLE, auth.mode());
        admin = true;
        auth.status(linked);
        assertTrue(methods.isEmpty());
        admin = false;
        auth.status(linked);
        auth.status(linked);
        auth.login("example-password", true, true);
        assertEquals(List.of("adm_auth_token_login"), methods);
        auth.result(new AuthResultPacket(1, "TOKEN_INVALID", ""));
        auth.status(linked);
        assertFalse(auth.snapshot().remember());
        assertFalse(settings.has(TOKEN));
        assertFalse(settings.has(LEGACY));
        assertEquals("token_invalid", auth.snapshot().error());
        assertEquals(1, methods.size());
    }

    @Test
    void lateSuccessCannotCompleteANewerLoginOrSurviveReset() {
        auth.status(linked);
        auth.login("short", true, true);
        assertEquals("pass_too_short", auth.snapshot().error());
        auth.login("example-password", true, true);
        auth.login("another-password", false, false);
        assertEquals(List.of("adm_auth_login"), methods);
        now += 9999;
        connection.tick();
        assertEquals(Mode.SENDING, auth.mode());
        now++;
        connection.tick();
        assertEquals(Mode.LOGIN, auth.mode());
        assertEquals("timeout", auth.snapshot().error());
        auth.login("next-password", true, true);
        auth.result(new AuthResultPacket(1, "SUCCESS", "", "stale"));
        assertEquals(Mode.SENDING, auth.mode());
        auth.reset(true);
        auth.result(new AuthResultPacket(2, "SUCCESS", "", "stale"));
        assertFalse(settings.has(TOKEN));
        assertEquals(Mode.WAITING, auth.mode());
    }

    @Test
    void migratesLegacyPasswordToDeviceTokenAndRevokesOnLogout() {
        settings.put(LEGACY, "legacy-password");
        auth.status(linked);
        assertEquals(List.of("adm_auth_login"), methods);
        assertFalse(auth.snapshot().toString().contains("legacy-password"));
        auth.result(new AuthResultPacket(1, "PASSWORD_CREATED", "", "device"));
        assertEquals(Mode.ADMIN, auth.mode());
        assertEquals("device", settings.getString(TOKEN));
        assertFalse(settings.has(LEGACY));
        assertFalse(auth.snapshot().toString().contains("device"));
        auth.logout();
        assertEquals("adm_auth_logout", methods.get(1));
        assertTrue(payloads.get(1).contains("device"));
        assertFalse(settings.has(TOKEN));
    }

    @Test
    void optingOutClearsOldCredentialsEvenIfServerIncludesAToken() {
        settings.put(TOKEN, "token");
        auth.autoLogin(false);
        auth.status(linked);
        assertTrue(methods.isEmpty());
        auth.login("example-password", false, false);
        auth.result(new AuthResultPacket(1, "SUCCESS", "", "ignore"));
        assertFalse(settings.has(TOKEN));
        assertFalse(auth.autoLogin());
        assertEquals(Mode.ADMIN, auth.mode());
    }

    @Test
    void aForeignServerCannotReadReplaceOrClearSavedCredentials() {
        settings.put(TOKEN, "local-token");
        connection.connect("example.org", 7002);
        connection.begin();
        methods.clear();
        payloads.clear();
        auth.status(linked);
        assertFalse(auth.snapshot().trusted());
        assertTrue(methods.isEmpty());
        auth.login("manual-password", true, true);
        assertFalse(AuthWire.read(AuthLoginPacket.class, payloads.get(0)).rememberDevice);
        auth.result(new AuthResultPacket(1, "SUCCESS", "", "foreign-token"));
        auth.logout();
        assertEquals("local-token", settings.getString(TOKEN));
        assertFalse(payloads.toString().contains("local-token"));
    }

    @Test
    void codeRequestsExpireCancelAndStopAfterLinking() {
        auth.status(unlinked);
        auth.requestLink();
        auth.requestLink();
        assertEquals(List.of("adm_discord_link_req"), methods);
        now += 10_000;
        connection.tick();
        assertEquals(Mode.UNLINKED, auth.mode());
        var result = new DiscordLinkInfoPacket(true, "SAMPLE", now + 2500, "");
        auth.linkInfo(result);
        assertNull(auth.snapshot().linkCode());
        auth.requestLink();
        auth.linkInfo(result);
        assertEquals(3, auth.snapshot().remainingSeconds());
        now += 1501;
        connection.tick();
        assertEquals(1, auth.snapshot().remainingSeconds());
        now += 999;
        connection.tick();
        assertEquals("code_expired", auth.snapshot().error());
        assertNull(auth.snapshot().linkCode());
        auth.requestLink();
        auth.cancelLink();
        auth.linkInfo(new DiscordLinkInfoPacket(true, "OLD", now + 4000, ""));
        assertEquals(Mode.UNLINKED, auth.mode());
        auth.requestLink();
        auth.linkInfo(new DiscordLinkInfoPacket(true, "NEW", now + 4000, ""));
        auth.status(linked);
        assertNull(auth.snapshot().linkCode());
        assertEquals(Mode.LOGIN, auth.mode());
    }

    @Test
    void aCodeCannotBeCopiedPastItsExpiryEvenWhenTheClockRanWhileCountingDown() {
        auth.status(unlinked);
        auth.requestLink();
        long expiresAt = now + 500;
        // Each read moves the clock, so the countdown's last step lands after the expiry.
        drift = 25;
        auth.linkInfo(new DiscordLinkInfoPacket(true, "SAMPLE", expiresAt, ""));
        drift = 0;
        assertEquals("SAMPLE", auth.snapshot().linkCode());
        now = expiresAt;
        auth.catchUp();
        assertNull(auth.snapshot().linkCode());
        assertEquals("code_expired", auth.snapshot().error());
    }

    @Test
    void staffSetupRequirementDoesNotGrantAccess() {
        auth.status(new AuthStatusPacket(true, "staff", true, false, false, 1));
        auth.login("first-password", true, true);
        auth.result(new AuthResultPacket(1, "SETUP_REQUIRED", ""));
        assertEquals("setup_required", auth.snapshot().error());
        assertEquals(Mode.LOGIN, auth.mode());
        assertFalse(settings.has(TOKEN));
    }
}
