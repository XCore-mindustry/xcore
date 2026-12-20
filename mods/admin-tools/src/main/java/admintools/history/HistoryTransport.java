package admintools.history;

import arc.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;

/** Only the current attempt has a deadline. A follow-up page reuses the request id, never its timer. */
public final class HistoryTransport {
    private static final int MAX_CHARS = 16_384;
    private final HistorySession state = new HistorySession();
    private final LongSupplier now;
    private final BooleanSupplier online;
    private final Consumer<String> send;
    private final Function<HistoryEntry, HistoryRow> present;
    private Runnable listener;
    private long nextRequest, selection;
    private Request queued;
    private long sendAt, deadline;
    private List<HistoryRow> rows = List.of();
    private boolean received;

    public static final class Request {
        public long requestId;
        public String type = "tile", uuid = "", cursor = "";
        public int x, y;
    }

    public record Snapshot(long selection, List<HistoryRow> rows, boolean received, boolean busy,
                           boolean failed, boolean more, boolean truncated) {}

    public HistoryTransport(LongSupplier now, BooleanSupplier online, Consumer<String> send,
                            Function<HistoryEntry, HistoryRow> present) {
        this.now = now;
        this.online = online;
        this.send = send;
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
        queued = null;
        deadline = 0;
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
        if (!state.ready() || !online.getAsBoolean()) return;
        clearSelection();
        var request = new Request();
        request.requestId = ++nextRequest;
        request.x = x;
        request.y = y;
        state.begin(request.requestId);
        enqueue(request);
    }

    public void more() {
        if (!state.more() || !online.getAsBoolean()) return;
        var request = new Request();
        request.requestId = state.request();
        request.cursor = state.cursor();
        state.loading();
        enqueue(request);
    }

    private void enqueue(Request request) {
        queued = request;
        deadline = 0;
        sendAt = now.getAsLong() + 120;
        changed();
    }

    public void tick() {
        if (queued == null && deadline == 0) return;
        long time = now.getAsLong();
        if (!online.getAsBoolean()) {
            reset();
        } else if (queued != null && time >= sendAt) {
            var request = queued;
            queued = null;
            deadline = time + 5000;
            send.accept(HistoryWire.write(request));
        } else if (deadline != 0 && time >= deadline) {
            deadline = 0;
            state.timeout(state.request());
            changed();
        }
    }

    public void page(String text) {
        long previous = state.request();
        if (!state.accept(read(HistoryPage.class, text))) return;
        if (state.request() != previous) selection++;
        queued = null;
        deadline = 0;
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
