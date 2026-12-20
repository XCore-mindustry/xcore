package admintools.client;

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
        session.connect("play.xcore.top", 7000);
        session.begin();
        assertTrue(session.trusted());
        session.connect("play.xcore.top.invalid", 7001);
        session.begin();
        assertFalse(session.trusted());
        session.connect(ClientSession.HOST, 7026);
        session.begin();
        assertFalse(session.trusted());
    }
}
