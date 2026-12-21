package admintools.history;

import admintools.client.ClientSession;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class HistoryTransportTest {
    private long now;
    private boolean online = true;
    private final List<String> sent = new ArrayList<>();
    private final ClientSession connection = new ClientSession("2.2", () -> online, (name, data) -> {
        if (name.equals(HistoryTransport.REQUEST)) sent.add(data);
    }, Runnable::run, () -> now);
    private final HistoryTransport history = new HistoryTransport(connection,
            entry -> HistoryRow.of(entry, "block", "#", entry.action));

    {
        connection.register(history);
    }

    private static String hello(String session) {
        var page = new HistoryPage();
        page.version = 2;
        page.sessionId = session;
        return HistoryWire.write(page);
    }

    private static String page(String session, long request, String cursor, long... sequences) {
        var page = new HistoryPage();
        page.version = 2;
        page.sessionId = session;
        page.requestId = request;
        page.nextCursor = cursor;
        page.entries = new HistoryEntry[sequences.length];
        for (int i = 0; i < sequences.length; i++) {
            var entry = page.entries[i] = new HistoryEntry();
            entry.name = "p" + sequences[i];
            entry.sequence = sequences[i];
        }
        return HistoryWire.write(page);
    }

    private HistoryTransport.Request lastRequest() {
        return HistoryWire.read(HistoryTransport.Request.class, sent.get(sent.size() - 1));
    }

    private void advance(long millis) {
        now += millis;
        connection.tick();
    }

    @Test
    void legacyIsAcceptedOnlyBeforeV2AndMasksTime() {
        history.legacy("[{\"name\":\"a\",\"time\":65537}]");
        var rows = history.snapshot().rows();
        assertEquals(1, rows.size());
        assertEquals(1, rows.get(0).seconds());

        history.session(hello("s"));
        assertTrue(history.snapshot().rows().isEmpty());
        history.legacy("[{\"name\":\"b\",\"time\":1}]");
        assertTrue(history.snapshot().rows().isEmpty());
    }

    @Test
    void rapidTapsSendOnlyTheLastRequestAfterQuiet() {
        history.session(hello("s"));
        history.tile(1, 1);
        advance(60);
        history.tile(2, 3);
        advance(119);
        assertTrue(sent.isEmpty());
        advance(1);
        assertEquals(1, sent.size());
        var request = lastRequest();
        assertTrue(request.requestId > 0);
        assertEquals(2, request.x);
        assertEquals(3, request.y);
        assertTrue(history.snapshot().busy());
    }

    @Test
    void followUpPageOwnsItsOwnDeadlineAndKeepsRows() {
        history.session(hello("s"));
        history.tile(0, 0);
        advance(120);
        long request = lastRequest().requestId;
        history.page(page("s", request, "c1", 1, 2));
        advance(3000);

        history.more();
        history.more();
        advance(120);
        assertEquals(2, sent.size(), "a second load is refused while busy");
        assertEquals("c1", lastRequest().cursor);
        assertEquals(request, lastRequest().requestId);

        advance(4999);
        assertTrue(history.snapshot().busy(), "the first attempt's timer is gone");
        advance(1);
        var snapshot = history.snapshot();
        assertTrue(snapshot.failed());
        assertFalse(snapshot.busy());
        assertEquals(2, snapshot.rows().size());
        assertTrue(snapshot.more(), "the cursor stays usable for a retry");
    }

    @Test
    void pagesMergeBySequence() {
        history.session(hello("s"));
        history.tile(0, 0);
        advance(120);
        long request = lastRequest().requestId;
        history.page(page("s", request, "c", 3, 1));
        history.more();
        history.page(page("s", request, "", 2, 1));
        assertEquals(List.of(1L, 2L, 3L), history.snapshot().rows().stream().map(HistoryRow::id).toList());
        assertFalse(history.snapshot().more());
    }

    @Test
    void serverPushReplacesTheCurrentSelection() {
        history.session(hello("s"));
        history.page(page("s", -1, "", 1));
        long selection = history.snapshot().selection();
        history.page(page("s", -2, "", 5));
        assertNotEquals(selection, history.snapshot().selection());
        assertEquals(List.of(5L), history.snapshot().rows().stream().map(HistoryRow::id).toList());
        history.page(page("s", -1, "", 9));
        assertEquals(List.of(5L), history.snapshot().rows().stream().map(HistoryRow::id).toList());
    }

    @Test
    void resetDropsQueuedRequestRowsAndOldSessionReplies() {
        history.session(hello("old"));
        history.page(page("old", -1, "c", 1));
        history.tile(0, 0);
        history.reset();
        advance(10_000);
        assertTrue(sent.isEmpty());
        assertTrue(history.snapshot().rows().isEmpty());
        assertFalse(history.snapshot().more());

        history.session(hello("new"));
        history.page(page("old", -5, "", 7));
        assertTrue(history.snapshot().rows().isEmpty());
    }

    @Test
    void aNewWorldCancelsThePendingSendAndItsTimeout() {
        history.session(hello("s"));
        history.tile(0, 0);
        connection.reset();
        advance(10_000);
        assertTrue(sent.isEmpty());
        assertFalse(history.snapshot().busy());
        assertFalse(history.snapshot().failed());
        assertNull(history.sessionId(), "TileLogger names the new world's session again");
    }

    @Test
    void offlineTapsAreIgnored() {
        history.session(hello("s"));
        online = false;
        history.tile(0, 0);
        advance(200);
        assertTrue(sent.isEmpty());
        assertFalse(history.snapshot().busy());
    }

    @Test
    void oversizedOrMalformedPacketsAreIgnored() {
        history.session(hello("s"));
        history.page("{");
        history.page("x".repeat(20_000));
        history.legacy("[null]");
        assertFalse(history.snapshot().received());
    }
}
