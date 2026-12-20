package admintools.rollback;

import org.xcore.protocol.packet.rollback.RollbackPackets.Kind;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

import static org.xcore.protocol.packet.rollback.RollbackPackets.*;

/** Stable wire order. A multi-tile building is always selected as a whole. */
record Selection(List<Row> rows, String mask) {
    record Row(int x, int y, int from, int to, int rotation, Kind kind, int size) {
        int left() { return x - (size - 1) / 2; }
        int bottom() { return y - (size - 1) / 2; }

        boolean contains(int tx, int ty) {
            return tx >= left() && tx < left() + size && ty >= bottom() && ty < bottom() + size;
        }
    }

    static Selection decode(int[] values, RollbackSession.Area area, IntUnaryOperator blockSize) {
        if (values == null || values.length > MAX_ROWS * STRIDE || values.length % STRIDE != 0)
            throw new IllegalArgumentException("Invalid preview length");
        var rows = new ArrayList<Row>();
        var mask = new StringBuilder();
        for (int i = 0; i < values.length; i += STRIDE) {
            int x = values[i], y = values[i+1], from = values[i+2], to = values[i+3];
            int rotation = values[i+4], kind = values[i+5];
            if (!area.contains(x, y) || from < 0 || to < 0 || rotation < 0 || rotation > 127
                    || kind < 0 || kind >= Kind.values().length)
                throw new IllegalArgumentException("Invalid preview entry");
            var action = Kind.values()[kind];
            int size = Math.max(blockSize.applyAsInt(from), blockSize.applyAsInt(to));
            if (size < 1 || size > 255) throw new IllegalArgumentException("Invalid size");
            rows.add(new Row(x, y, from, to, rotation, action, size));
            mask.append(action.selectable() ? '1' : '0');
        }
        return new Selection(List.copyOf(rows), mask.toString());
    }

    int at(int x, int y) {
        int skipped = -1;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            if (row.contains(x, y)) {
                if (row.kind.selectable()) return i;
                skipped = i;
            }
        }
        return skipped;
    }

    boolean selected(int index) { return mask.charAt(index) == '1'; }

    int selectedCount() {
        int n = 0;
        for (int i = 0; i < mask.length(); i++) if (selected(i)) n++;
        return n;
    }

    int count(Kind kind, boolean selectedOnly) {
        int n = 0;
        for (int i = 0; i < rows.size(); i++)
            if (rows.get(i).kind == kind && (!selectedOnly || selected(i))) n++;
        return n;
    }

    Selection toggle(int index) {
        if (index < 0 || index >= rows.size() || !rows.get(index).kind.selectable()) return this;
        var bits = mask.toCharArray();
        bits[index] = selected(index) ? '0' : '1';
        return new Selection(rows, new String(bits));
    }

    Selection category(Kind kind) {
        if (!kind.selectable()) return this;
        var bits = mask.toCharArray();
        boolean enable = count(kind, true) != count(kind, false);
        for (int i = 0; i < rows.size(); i++)
            if (rows.get(i).kind == kind) bits[i] = enable ? '1' : '0';
        return new Selection(rows, new String(bits));
    }

    Selection keepBuildings() {
        var bits = mask.toCharArray();
        for (int i = 0; i < rows.size(); i++)
            if (rows.get(i).kind == Kind.REMOVE || rows.get(i).kind == Kind.REPLACE)
                bits[i] = '0';
        return new Selection(rows, new String(bits));
    }
}
