package admintools.history;

import admintools.client.ClientSession;
import admintools.client.Deadline;
import arc.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Only the current attempt has a deadline. A follow-up page reuses the request id, never its timer. */
public final class HistoryTransport implements ClientSession.Part {
    static final String REQUEST = "tilelogger_history_request";
    static final long QUIET_MILLIS = 120, TIMEOUT_MILLIS = 5000;
    private static final int MAX_CHARS = 16_384;
    private final HistorySession state = new HistorySession();
    private final ClientSession connection;
    private final Function<HistoryEntry, HistoryRow> present;
    private Runnable listener;
    private long nextRequest, selection;
    private Deadline queued, deadline;
    private List<HistoryRow> rows = List.of();
    private boolean received;

    public static final class Request {
        public long requestId;
        public String type = "tile", uuid = "", cursor = "";
        public int x, y;
    }

    public record Snapshot(long selection, List<HistoryRow> rows, boolean received, boolean busy,
                           boolean failed, boolean more, boolean truncated) {}

    public HistoryTransport(ClientSession connection, Function<HistoryEntry, HistoryRow> present) {
        this.connection = connection;
        this.present = present;
    }

    public void observe(Runnable listener) {
        this.listener = listener;
    }

    public String sessionId() { return state.ready() ? state.session() : null; }

    public Snapshot snapshot() {
        return new Snapshot(selection, rows, received, state.busy(), state.failed(), state.more(), state.truncated());
    }

    private void changed() {
        if (listener != null) listener.run();
    }

    private void clearSelection() {
        selection++;
        rows = List.of();
        received = false;
        queued = Deadline.cancel(queued);
        deadline = Deadline.cancel(deadline);
    }

    @Override
    public void reset(boolean server) {
        reset();
    }

    public void reset() {
        state.reset();
        clearSelection();
        changed();
    }

    public void session(String text) {
        var hello = read(HistoryPage.class, text);
        if (hello == null || hello.version != 2 || hello.sessionId == null || hello.sessionId.isEmpty()
                || hello.sessionId.equals(state.session())) return;
        clearSelection();
        state.session(hello.sessionId);
        changed();
    }

    public void tile(int x, int y) {
        if (!state.ready() || !connection.online()) return;
        clearSelection();
        var request = new Request();
        request.requestId = ++nextRequest;
        request.x = x;
        request.y = y;
        state.begin(request.requestId);
        enqueue(request);
    }

    public void more() {
        if (!state.more() || !connection.online()) return;
        var request = new Request();
        request.requestId = state.request();
        request.cursor = state.cursor();
        state.loading();
        enqueue(request);
    }

    /** Rapid taps replace the waiting request, so only the last one is sent once input is quiet. */
    private void enqueue(Request request) {
        Deadline.cancel(queued);
        deadline = Deadline.cancel(deadline);
        queued = connection.after(QUIET_MILLIS, () -> {
            queued = null;
            deadline = connection.after(TIMEOUT_MILLIS, () -> {
                deadline = null;
                state.timeout(state.request());
                changed();
            });
            connection.sendAny(REQUEST, HistoryWire.write(request));
        });
        changed();
    }

    public void page(String text) {
        long previous = state.request();
        if (!state.accept(read(HistoryPage.class, text))) return;
        if (state.request() != previous) selection++;
        queued = Deadline.cancel(queued);
        deadline = Deadline.cancel(deadline);
        publish(state.entries());
    }

    public void legacy(String text) {
        if (state.ready()) return;
        var entries = read(HistoryEntry[].class, text);
        if (entries == null || entries.length > HistorySession.MAX_ENTRIES) return;
        int id = 0;
        for (HistoryEntry entry : entries) {
            if (entry == null) return;
            entry.time &= 0xffff;
            entry.legacy = true;
            entry.sequence = ++id;
        }
        selection++;
        publish(entries);
    }

    private void publish(HistoryEntry[] entries) {
        var snapshot = new ArrayList<HistoryRow>(entries.length);
        for (var entry : entries) snapshot.add(present.apply(entry));
        rows = List.copyOf(snapshot);
        received = true;
        changed();
    }

    private static <T> T read(Class<T> type, String text) {
        if (text == null || text.length() > MAX_CHARS) return null;
        try {
            return HistoryWire.read(type, text);
        } catch (RuntimeException invalid) {
            Log.warn("[AdminTools] Invalid history packet");
            return null;
        }
    }
}
