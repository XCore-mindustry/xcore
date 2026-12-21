package admintools.rollback;

import admintools.client.ClientSession;
import admintools.history.HistoryWire;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.xcore.protocol.packet.rollback.RollbackPackets.*;

class RollbackSessionTest {
    private final List<String> sent = new ArrayList<>();
    private long time;
    private int changes;
    private final ClientSession connection = new ClientSession("2.2", () -> true,
            (type, packet) -> sent.add(packet), Runnable::run, () -> time);
    private final RollbackSession state = new RollbackSession(connection, id -> id == 7 ? 3 : 1, () -> changes++);

    private <T> T sent(Class<T> type, int index) {
        return HistoryWire.read(type, sent.get(index));
    }

    /** Runs the connection's deadlines and says whether any of them changed the view. */
    private boolean tick() {
        int before = changes;
        connection.tick();
        return changes != before;
    }

    private Result request() {
        state.reset("world");
        state.draft("#482", 3);
        state.pick();
        state.tap(16, 14);
        state.tap(4, 5);
        state.preview();
        var query = sent(Preview.class, sent.size() - 1);
        assertEquals(482, query.pid);
        assertEquals(4, query.x1);
        assertEquals(5, query.y1);
        assertEquals(16, query.x2);
        assertEquals(14, query.y2);
        var result = new Result();
        result.id = query.id;
        result.session = query.session;
        result.status = "preview";
        result.name = "Quasar";
        result.token = "ticket";
        result.rows = new int[]{
                8, 8, 0, 7, 0, Kind.RESTORE.ordinal(),
                10, 8, 2, 1, 0, Kind.REPLACE.ordinal(),
                12, 8, 2, 0, 0, Kind.REMOVE.ordinal(),
                13, 8, 3, 3, 1, Kind.CONFIGURE.ordinal(),
                14, 8, 4, 0, 0, Kind.PROTECTED.ordinal()};
        return HistoryWire.read(Result.class, HistoryWire.write(result));
    }

    private Selection selection() { return state.view().selection(); }

    @Test void mapAndCategorySelectionShareOneImmutableMask() {
        assertTrue(state.receive(request()));
        var original = selection();
        assertEquals("11110", original.mask());
        state.tap(7, 9);
        assertEquals("01110", selection().mask());
        state.toggle(Kind.RESTORE);
        assertEquals("11110", selection().mask());
        state.toggle(Kind.RESTORE);
        assertEquals("01110", selection().mask());
        state.toggle(Kind.RESTORE);
        state.keepBuildings();
        assertEquals("10010", selection().mask());
        state.tap(14, 8);
        state.toggle(Kind.PROTECTED);
        assertEquals("10010", selection().mask());
        state.apply(original);
        state.compare(true);
        state.apply(selection());
        state.tap(8, 8);
        assertEquals(1, sent.size());
        state.compare(false);
        state.apply(selection());
        state.apply(selection());
        assertEquals(2, sent.size());
        var apply = sent(Apply.class, 1);
        assertEquals("ticket", apply.token);
        assertEquals("10010", apply.mask);
        var result = new Result();
        result.session = apply.session;
        result.id = apply.id;
        result.status = "done";
        result.applied = 1;
        assertTrue(state.receive(result));
        assertEquals("done", state.view().status());
        assertEquals(2, state.view().requested());
        assertEquals(1, state.view().applied());
        assertNull(selection());
    }

    @Test void ignoresStaleAndCrossSessionResponses() {
        var response = request();
        response.id++;
        assertFalse(state.receive(response));
        response.id--;
        response.session = "other";
        assertFalse(state.receive(response));
        state.reset(null);
        response.session = "world";
        assertFalse(state.receive(response));
        assertNull(selection());
        assertNull(state.view().area());
        assertEquals("offline", state.view().status());
    }

    @Test void expiredConfirmationCannotSendOrKeepTheOverlay() {
        state.receive(request());
        var choice = selection();
        time += PREVIEW_TTL_MILLIS;
        state.apply(choice);
        assertEquals(1, sent.size());
        assertNull(selection());
        assertEquals("stale", state.view().status());
    }

    @Test void previewLifetimeCountsFromTheRequestNotTheReply() {
        var response = request();
        time = 5_000;
        assertTrue(state.receive(response));
        time = PREVIEW_TTL_MILLIS - 1;
        assertFalse(tick());
        time = PREVIEW_TTL_MILLIS;
        assertTrue(tick());
        assertEquals("stale", state.view().status());
    }

    @Test void zeroAndNegativePidsAreSent() {
        for (int pid : new int[]{0, -12}) {
            state.reset("world");
            state.draft("#" + pid, 3);
            state.pick();
            state.tap(4, 4);
            state.tap(4, 4);
            state.preview();
            assertEquals(pid, sent(Preview.class, sent.size() - 1).pid);
        }
        assertEquals(2, sent.size());
    }

    @Test void timeoutAfterConfirmationNeverRetriesOrReportsFailureAsCertain() {
        var preview = request();
        time = 10_001;
        assertTrue(tick());
        assertFalse(state.receive(preview));
        assertEquals("timeout", state.view().status());
        state.receive(request());
        var old = selection();
        state.apply(old);
        time += 10_001;
        assertTrue(tick());
        state.apply(old);
        assertEquals("unknown", state.view().status());
        assertEquals(3, sent.size());
    }

    @Test void rejectsMalformedOrOutOfBoundsRows() {
        for (int[] invalid : new int[][]{null, {1}, {0, 0, 1, 0, 0, 1}, {8, 8, 0, 1, 0, 7},
                new int[STRIDE * (MAX_ROWS + 1)]}) {
            var response = request();
            response.rows = invalid;
            state.receive(response);
            assertEquals("error", state.view().status());
            assertNull(selection());
        }
    }

    @Test void missingAreaAndInvalidPidCannotSend() {
        state.reset("world");
        state.draft("123", 2);
        state.preview();
        state.pick();
        state.tap(4, 4);
        state.preview();
        state.tap(4, 4);
        state.draft("all", 5);
        state.preview();
        assertEquals("invalid", state.view().status());
        assertTrue(sent.isEmpty());
    }
}
