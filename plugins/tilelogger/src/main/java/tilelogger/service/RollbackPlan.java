package tilelogger.service;

import arc.util.Log;
import com.ospx.flubundle.Args;
import org.xcore.plugin.cloud.exception.XCoreCommandException;
import org.xcore.protocol.packet.rollback.RollbackPackets;
import org.xcore.protocol.packet.rollback.RollbackPackets.Kind;
import tilelogger.Rect;
import tilelogger.TileLogger;
import tilelogger.TileState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** A native plan lives only for the current game-thread call. Only immutable rows survive a preview. */
final class RollbackPlan implements AutoCloseable {
    record Row(int x, int y, int from, int to, int rotation, Kind kind, long before, long after) {}

    private final Rect area;
    private final TileState[] changes;
    private final List<Row> rows;

    static RollbackPlan open(Rect area, String uuid, int teams, long cutoff) {
        TileState[] changes;
        try {
            changes = TileLogger.planRollback(area, uuid, teams, cutoff);
        } catch (IllegalArgumentException failure) {
            Log.info("[TileLogger] Rollback plan rejected: @", failure.getMessage());
            throw new XCoreCommandException("Rollback crosses a payload move".equals(failure.getMessage())
                    ? "tilelogger-error-payload" : "tilelogger-error-plan");
        }
        try {
            return new RollbackPlan(area, changes);
        } catch (RuntimeException | Error error) {
            discard(changes);
            throw error;
        }
    }

    private RollbackPlan(Rect area, TileState[] changes) {
        this.area = area;
        this.changes = changes;
        if (changes.length > TileLoggerService.MAX_MUTATIONS)
            throw new XCoreCommandException("tilelogger-error-mutations", Args.of("max", TileLoggerService.MAX_MUTATIONS));
        var reserved = new HashSet<Integer>();
        var entries = new ArrayList<Row>();
        for (var change : changes) {
            var tile = change.tile();
            int from = tile == null ? 0 : Short.toUnsignedInt(tile.blockID());
            int to = change.destroy ? 0 : change.block;
            Kind kind = switch (WorldEdits.validate(change, area, reserved)) {
                case PROTECTED -> Kind.PROTECTED;
                case CONFLICT -> Kind.CONFLICT;
                case UNRESTORABLE -> Kind.UNSUPPORTED;
                case OK -> {
                    if (to == 0) yield Kind.REMOVE;
                    if (from == 0) yield Kind.RESTORE;
                    yield from == to ? Kind.CONFIGURE : Kind.REPLACE;
                }
            };
            entries.add(new Row(change.x, change.y, from, to, change.rotation, kind,
                    change.expectedSequence, change.sequence));
        }
        rows = List.copyOf(entries);
    }

    Rect area() { return area; }
    TileState change(int index) { return changes[index]; }
    List<Row> rows() { return rows; }

    int[] displayRows() {
        int[] wire = new int[rows.size() * RollbackPackets.STRIDE];
        int i = 0;
        for (Row row : rows) {
            wire[i++] = row.x();
            wire[i++] = row.y();
            wire[i++] = row.from();
            wire[i++] = row.to();
            wire[i++] = row.rotation();
            wire[i++] = row.kind().ordinal();
        }
        return wire;
    }

    static boolean validMask(List<Row> rows, String mask) {
        if (mask == null || mask.length() != rows.size() || mask.indexOf('1') < 0) return false;
        for (int i = 0; i < rows.size(); i++) {
            char bit = mask.charAt(i);
            if (bit != '0' && (bit != '1' || !rows.get(i).kind().selectable())) return false;
        }
        return true;
    }

    private static void discard(TileState[] changes) {
        if (changes.length != 0) TileLogger.discardPlan(changes[0].planId);
    }

    @Override public void close() { discard(changes); }
}
