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
    private long now;
    private final ClientSession session = new ClientSession("2.2", () -> online,
            (name, value) -> sent.add(name + "=" + value), queued::add, () -> now);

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
        assertEquals(List.of("tilelogger_hello=2", "adm_mod_end=2.2", "adm_mod_features=tolerant-readers",
                "tilelogger_hello=2", "tilelogger_hello=2"), sent);
        assertTrue(session.trusted());
        online = false;
        session.reset();
        session.hello();
        session.begin();
        assertFalse(session.active());
        assertEquals(5, sent.size());
    }

    @Test
    void serverFeaturesCountOnlyAfterTheHandshakeAndOnlyForThatConnection() {
        session.connect(ClientSession.HOST, 7002);
        session.features("ban-rollback");
        assertFalse(session.announcedFeatures(), "before the handshake");
        session.begin();
        assertFalse(session.announcedFeatures(), "an older plugin says nothing");
        assertFalse(session.supports("ban-rollback"));
        session.features("ban-rollback,later.thing");
        session.features("");
        assertTrue(session.supports("ban-rollback"), "only the first answer counts");
        assertTrue(session.supports("later.thing"));
        session.reset();
        assertTrue(session.supports("ban-rollback"), "a new world on the same server keeps them");
        session.connect(ClientSession.HOST, 7003);
        session.begin();
        assertFalse(session.announcedFeatures());
        session.features("");
        assertTrue(session.announcedFeatures());
        assertFalse(session.supports("ban-rollback"));
        online = false;
        assertFalse(session.announcedFeatures());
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
    void everyPartResetsInOrderAndHearsWhetherTheServerChanged() {
        var heard = new ArrayList<String>();
        session.register(server -> heard.add("first " + server), new ClientSession.Part() {
            @Override public void reset(boolean server) { heard.add("second " + server); }
            @Override public void loaded() { heard.add("loaded"); }
        });
        session.connect(ClientSession.HOST, 7002);
        session.reset();
        session.loaded();
        assertEquals(List.of("first true", "second true", "first false", "second false", "loaded"), heard);
        assertEquals(List.of("tilelogger_hello=2"), sent, "a loaded world greets TileLogger on any server");
    }

    @Test
    void aResetCancelsEveryDeadlineBeforeAnyPartHearsOfIt() {
        var fired = new ArrayList<String>();
        var old = session.after(100, () -> fired.add("old"));
        session.register(server -> assertFalse(old.pending()));
        session.reset();
        session.after(100, () -> fired.add("new"));
        now = 100;
        session.tick();
        assertEquals(List.of("new"), fired);
        assertTrue(old.over(), "a cancelled deadline is over");
    }

    @Test
    void aDeadlineRunsOnceAndOneItSchedulesWaitsForTheNextTick() {
        var fired = new ArrayList<String>();
        session.after(10, () -> {
            fired.add("first");
            session.after(0, () -> fired.add("second"));
        });
        now = 9;
        session.tick();
        assertTrue(fired.isEmpty());
        now = 10;
        session.tick();
        assertEquals(List.of("first"), fired);
        session.tick();
        session.tick();
        assertEquals(List.of("first", "second"), fired);
    }

    @Test
    void aCallerCanSettleADeadlineBetweenTicks() {
        var fired = new ArrayList<String>();
        var deadline = session.after(10, () -> fired.add("due"));
        now = 9;
        assertFalse(deadline.over());
        now = 10;
        assertTrue(deadline.over());
        assertTrue(deadline.over());
        session.tick();
        assertEquals(List.of("due"), fired);
    }

    @Test
    void anActionThatEndsTheWorldStopsTheRestOfTheTick() {
        var fired = new ArrayList<String>();
        session.after(0, session::reset);
        session.after(0, () -> fired.add("late"));
        session.tick();
        assertTrue(fired.isEmpty());
    }

    @Test
    void tileLoggerPacketsNeedOnlyAConnectionAndAdminPacketsNeedTheHandshake() {
        session.connect("example.org", 7002);
        session.send("admin", "x");
        session.sendAny("tilelogger", "y");
        online = false;
        session.sendAny("tilelogger", "z");
        assertEquals(List.of("tilelogger=y"), sent);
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
