package admintools.client;

import arc.Core;
import arc.mock.MockSettings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClientSessionTest {
    private final List<String> sent = new ArrayList<>();
    private final List<Runnable> queued = new ArrayList<>();
    private boolean online = true;
    private final ClientSession session = new ClientSession("2.2", () -> online,
            (name, value) -> sent.add(name + "=" + value), queued::add);

    @BeforeEach
    void settings() {
        Core.settings = new MockSettings();
    }

    @Test
    void versionAlwaysPrecedesPostHandshakeHelloIncludingWorldLoadedFirst() {
        session.connect(ClientSession.HOST, 7002);
        session.hello();
        assertFalse(session.active());
        session.begin();
        session.hello();
        assertEquals(List.of("tilelogger_hello=2", "adm_mod_end=2.2", "tilelogger_hello=2", "tilelogger_hello=2"), sent);
        assertTrue(session.trusted());
        online = false;
        session.reset();
        session.hello();
        session.begin();
        assertFalse(session.active());
        assertEquals(4, sent.size());
    }

    @Test
    void checksGenerationBeforeAndAfterTheMainThreadHop() {
        session.post(() -> fail("no handshake"));
        session.connect("play.xcore.top", 7001);
        session.begin();
        session.post(() -> fail("before reset"));
        session.reset();
        session.post(() -> fail("before reconnect"));
        session.connect("other.example", 7002);
        session.begin();
        session.post(() -> sent.add("live"));
        assertEquals(3, queued.size());
        queued.forEach(Runnable::run);
        assertTrue(sent.contains("live"));
        assertFalse(session.trusted());
    }

    @Test
    void onlyPortalAddressesCanReceiveSavedCredentials() {
        session.connect(ClientSession.HOST, 7000);
        session.begin();
        assertTrue(session.trusted());
        // Older clients trusted this name, but XCore never owned the domain.
        session.connect("play.xcore.top", 7000);
        session.begin();
        assertFalse(session.trusted());
        session.connect("play.xcore.top.invalid", 7001);
        session.begin();
        assertFalse(session.trusted());
        session.connect(ClientSession.HOST, 7026);
        session.begin();
        assertFalse(session.trusted());
    }

    @Test
    void aListFromAJustRestartedServerDoesNotHideTheOthers() {
        mindustry.Vars.defaultServers.add(new mindustry.net.ServerGroup("XCore", new String[]{"1.1.1.1:7001", "1.1.1.1:7002"}));
        try {
            Servers.remember(":7001", "1.1.1.1");
            assertEquals(List.of(new Servers.Address("1.1.1.1", 7001), new Servers.Address("1.1.1.1", 7002)), Servers.portal());
        } finally {
            mindustry.Vars.defaultServers.clear();
        }
    }

    @Test
    void aServerListFromXcoreMovesTrustToTheNewHost() {
        session.connect("5.6.7.8", 7001);
        session.begin();
        assertFalse(session.trusted());
        Servers.remember(":7001,5.6.7.8:7002,bad,:x", "5.6.7.8");
        assertEquals(List.of(new Servers.Address("5.6.7.8", 7001), new Servers.Address("5.6.7.8", 7002)), Servers.portal());
        session.connect("5.6.7.8", 7001);
        session.begin();
        assertTrue(session.trusted());
        // The fixed host stays trusted for clients that come back after a long time.
        session.connect(ClientSession.HOST, 7003);
        session.begin();
        assertTrue(session.trusted());
    }
}
