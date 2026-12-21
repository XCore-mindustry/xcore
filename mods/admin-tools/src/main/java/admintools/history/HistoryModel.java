package admintools.history;

import admintools.history.HistoryTransport.Snapshot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

record HistoryModel(Snapshot data, String query, Sort sort, boolean ascending, List<HistoryRow> matches,
                    int page, long selected, int part) {
    static final int PAGE_SIZE = 7;
    static final int CHUNK = 700;

    enum Sort {
        PLAYER("table.player", Comparator.comparing(HistoryRow::player, String.CASE_INSENSITIVE_ORDER)),
        TIME("history.time", Comparator.comparingLong(HistoryRow::seconds)),
        CONFIG("history.config", Comparator.comparing(HistoryRow::description, String.CASE_INSENSITIVE_ORDER));

        final String key;
        final Comparator<HistoryRow> order;

        Sort(String key, Comparator<HistoryRow> order) {
            this.key = "admintools." + key;
            this.order = order.thenComparingLong(HistoryRow::id);
        }
    }

    static HistoryModel initial(Snapshot data) {
        return filter(data, "", Sort.TIME, false, 0);
    }

    HistoryModel search(String text) {
        return filter(data, text, sort, ascending, 0);
    }

    HistoryModel order(Sort column) {
        return filter(data, query, column, column != sort || !ascending, 0);
    }

    HistoryModel refresh(Snapshot next) {
        boolean same = data.selection() == next.selection();
        if (same && data.rows() == next.rows()) {
            return new HistoryModel(next, query, sort, ascending, matches, page, selected, part);
        }
        var model = filter(next, query, sort, ascending, same ? page : 0);
        // A further page of the same tile keeps the open row when it is still on screen.
        if (!same || selected == 0) return model;
        for (var row : model.visible()) {
            if (row.id() == selected) {
                return new HistoryModel(next, query, sort, ascending, model.matches, model.page, selected,
                        Math.min(part, parts(row) - 1));
            }
        }
        return model;
    }

    private static HistoryModel filter(Snapshot data, String query, Sort sort, boolean ascending, int page) {
        var results = new ArrayList<HistoryRow>();
        String needle = query.trim().toLowerCase(Locale.ROOT);
        for (var row : data.rows()) {
            if (row.search().contains(needle)) results.add(row);
        }
        results.sort(ascending ? sort.order : sort.order.reversed());
        return new HistoryModel(data, query, sort, ascending, List.copyOf(results),
                Math.min(page, pages(results.size()) - 1), 0, 0);
    }

    int pages() {
        return pages(matches.size());
    }

    private static int pages(int size) {
        return Math.max(1, (size + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    List<HistoryRow> visible() {
        int start = page * PAGE_SIZE;
        return matches.subList(start, Math.min(start + PAGE_SIZE, matches.size()));
    }

    HistoryModel move(int delta) {
        int next = page + delta;
        if (next < 0 || next >= pages()) return this;
        return new HistoryModel(data, query, sort, ascending, matches, next, 0, 0);
    }

    HistoryModel toggle(long id) {
        if (visible().stream().noneMatch(row -> row.id() == id)) return this;
        return new HistoryModel(data, query, sort, ascending, matches, page, selected == id ? 0 : id, 0);
    }

    HistoryModel detail(int delta) {
        int next = part + delta;
        for (var row : visible()) {
            if (row.id() == selected && next >= 0 && next < parts(row)) {
                return new HistoryModel(data, query, sort, ascending, matches, page, selected, next);
            }
        }
        return this;
    }

    // Even a single configuration can exceed the wire budget. Keep every Unicode code point accessible.
    static int parts(HistoryRow row) {
        String text = row.description();
        return Math.max(1, (text.codePointCount(0, text.length()) + CHUNK - 1) / CHUNK);
    }

    String detail(HistoryRow row) {
        String text = row.description();
        int from = text.offsetByCodePoints(0, part * CHUNK);
        int to = part + 1 == parts(row) ? text.length() : text.offsetByCodePoints(from, CHUNK);
        return text.substring(from, to);
    }
}
