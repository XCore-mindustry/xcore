package admintools.rollback;

import admintools.history.HistoryRow;

import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.IntUnaryOperator;
import java.util.function.LongSupplier;

import static org.xcore.protocol.packet.rollback.RollbackPackets.*;

/** Owns a draft and at most one request. Neither the view nor the overlay can send a packet. */
final class RollbackSession {
    record Area(int x1, int y1, int x2, int y2) {
        static Area between(int ax, int ay, int bx, int by) {
            return new Area(Math.min(ax, bx), Math.min(ay, by), Math.max(ax, bx), Math.max(ay, by));
        }
        boolean contains(int x, int y) { return x >= x1 && x <= x2 && y >= y1 && y <= y2; }
        String size() { return (x2 - x1 + 1) + " × " + (y2 - y1 + 1); }
    }
    record View(String pid, int minutes, Area area, String status, Selection selection, String name,
                boolean compare, int applied, int requested) {}

    private static final Set<String> ERRORS = Set.of("error", "invalid", "limit", "missing", "stale", "busy", "payload");
    private final BiConsumer<String, Object> send;
    private final LongSupplier now;
    private final IntUnaryOperator blockSize;
    private long serial, pending, started, deadline;
    private String session, token;
    private String pid = "", name = "", status = "offline";
    private int minutes = 3, applied, requested;
    private Area area;
    private Selection selection;
    private boolean compare;

    RollbackSession(BiConsumer<String, Object> send, LongSupplier now, IntUnaryOperator blockSize) {
        this.send = send;
        this.now = now;
        this.blockSize = blockSize;
    }

    View view() { return new View(pid, minutes, area, status, selection, name, compare, applied, requested); }
    boolean picking() { return status.equals("first") || status.equals("second"); }
    boolean applying() { return status.equals("applying"); }
    boolean busy() { return pending != 0; }
    boolean available() { return session != null; }

    void reset(String ready) {
        session = ready;
        pid = "";
        minutes = 3;
        applied = requested = 0;
        area = null;
        clear(ready == null ? "offline" : "setup");
    }

    private void clear(String next) {
        pending = 0;
        selection = null;
        compare = false;
        token = null;
        name = "";
        status = next;
    }

    void edit() {
        if (picking()) area = null;
        if (!busy()) clear(available() ? "setup" : "offline");
    }

    void draft(String pid, int minutes) {
        if (busy() || selection != null) return;
        this.pid = pid.trim();
        this.minutes = minutes;
    }

    void pick() {
        if (!available() || busy()) return;
        area = null;
        clear("first");
    }

    void tap(int x, int y) {
        if (status.equals("first")) {
            area = new Area(x, y, x, y);
            status = "second";
        } else if (status.equals("second")) {
            area = Area.between(area.x1, area.y1, x, y);
            status = "setup";
        } else if (selection != null && !compare && !busy()) {
            selection = selection.toggle(selection.at(x, y));
        }
    }

    void toggle(Kind kind) {
        if (selection != null && !busy()) selection = selection.category(kind);
    }

    void keepBuildings() {
        if (selection != null && !busy()) selection = selection.keepBuildings();
    }

    void compare(boolean value) {
        if (selection != null && !busy()) compare = value;
    }

    void preview() {
        if (!available() || busy() || picking() || selection != null) return;
        Preview query = new Preview();
        try {
            query.pid = Integer.parseInt(pid.startsWith("#") ? pid.substring(1) : pid);
        } catch (NumberFormatException badPid) {
            clear("invalid");
            return;
        }
        if (area == null || query.pid == HistoryRow.NO_PID || minutes < 1 || minutes > MAX_MINUTES) {
            clear("invalid");
            return;
        }
        query.session = session;
        query.x1 = area.x1;
        query.y1 = area.y1;
        query.x2 = area.x2;
        query.y2 = area.y2;
        query.minutes = minutes;
        query.id = start("loading");
        send.accept(PREVIEW, query);
    }

    void apply(Selection confirmed) {
        if (confirmed == null || confirmed != selection || busy() || compare || tick()) return;
        requested = selection.selectedCount();
        if (requested == 0) return;
        Apply query = new Apply();
        query.session = session;
        query.token = token;
        query.mask = selection.mask();
        query.id = start("applying");
        send.accept(APPLY, query);
    }

    private long start(String next) {
        status = next;
        started = now.getAsLong();
        deadline = started + 10_000;
        return pending = ++serial;
    }

    boolean tick() {
        if ((!busy() && selection == null) || now.getAsLong() < deadline) return false;
        if (!busy()) clear("stale");
        else clear(applying() ? "unknown" : "timeout");
        return true;
    }

    boolean receive(Result result) {
        if (result == null || !busy() || result.id != pending || !session.equals(result.session)) return false;
        if (result.status != null && ERRORS.contains(result.status)) {
            clear(result.status);
        } else if (status.equals("applying")) {
            applied = result.applied;
            clear("done".equals(result.status) && applied >= 0 && applied <= requested ? "done" : "unknown");
        } else if ("preview".equals(result.status) && result.token != null && !result.token.isBlank()
                && result.token.length() <= 64 && result.name != null && result.name.length() <= 64) {
            try {
                selection = Selection.decode(result.rows, area, blockSize);
                pending = 0;
                // The server's clock started before the reply arrived; counting from the request never outlives it.
                deadline = started + PREVIEW_TTL_MILLIS;
                name = result.name;
                token = result.token;
                status = "preview";
                if (selection.rows().isEmpty()) clear("empty");
            } catch (RuntimeException malformed) {
                clear("error");
            }
        } else clear("error");
        return true;
    }
}
