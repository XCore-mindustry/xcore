package admintools.history;

import admintools.client.ui.PanelSize;
import mindustry.gen.Iconc;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Accent;
import org.xcore.ui.kit.Kit;
import org.xcore.ui.kit.TextWidth;
import org.xcore.ui.runtime.RenderContext;

import java.util.List;

final class HistoryView {
    private HistoryView() {}

    static VNode render(HistoryModel model, PanelSize size, RenderContext ctx, boolean rollback) {
        float width = size.width();
        return Ui.table(window -> {
            window.field("history.search", f -> f.value(model.query()).hint(Text.t("admintools.search.history"))
                    .maxLength(256).layout(l -> l.width(width).height(Kit.FIELD_HEIGHT).padBottom(Kit.TAB_GAP))).row();
            window.slot(HistoryController.RESULTS, slot -> {
                slot.layout(l -> l.grow());
                slot.add(Ui.table(results -> {
                    results.layout(l -> l.grow());
                    if (!size.shortPanel()) sort(results, model, width, ctx);
                    results.add(size.list("history.scroll", list -> {
                        if (size.shortPanel()) sort(list, model, width, ctx);
                        list.slot(HistoryController.ROWS, rows -> rows(rows, model, width, ctx, rollback)).row();
                        if (size.shortPanel()) status(list, model, width, ctx);
                    })).row();
                    if (model.pages() > 1) {
                        String text = (model.page() + 1) + " / " + model.pages();
                        results.add(Kit.pager(width, text, model.page() > 0 ? "history.previous" : null,
                                model.page() + 1 < model.pages() ? "history.next" : null, null)).row();
                    }
                    if (!size.shortPanel()) status(results, model, width, ctx);
                }));
            });
        });
    }

    private static void sort(Ui.TableBuilder table, HistoryModel model, float width, RenderContext ctx) {
        table.add(Ui.table(strip -> {
            strip.layout(l -> l.padBottom(Kit.TAB_GAP));
            var columns = HistoryModel.Sort.values();
            float cell = (width - (columns.length - 1) * Kit.TAB_GAP) / columns.length;
            for (int i = 0; i < columns.length; i++) {
                var column = columns[i];
                boolean selected = column == model.sort();
                String direction = selected ? " " + (model.ascending() ? Iconc.upOpen : Iconc.downOpen) : "";
                String title = TextWidth.fit(ctx.t(column.key), cell - Kit.BUTTON_INSET - TextWidth.of(direction));
                String text = (selected ? "[#" + Accent.TEAL.color() + "]" : "[lightgray]") + title + direction + "[]";
                if (i > 0) strip.space(l -> l.width(Kit.TAB_GAP));
                strip.add(Kit.button(new Kit.Action(text, "history.sort." + column), cell));
            }
        })).row();
    }

    private static void rows(Ui.TableBuilder rows, HistoryModel model, float width, RenderContext ctx, boolean rollback) {
        var data = model.data();
        if (model.matches().isEmpty()) {
            String key = data.busy() ? "loading" : data.failed() ? "failed" : !data.received() ? "hint"
                    : data.rows().isEmpty() ? "empty" : "no_matches";
            rows.add(Kit.note(width, t(ctx, key)));
            return;
        }
        for (var row : model.visible()) {
            boolean selected = model.selected() == row.id();
            rows.add(Kit.row("history.select." + row.id(), width, selected, true, (line, inner) -> {
                String clock = (row.valid() ? "[white]" : "[lightgray]") + row.clock() + "[]";
                float time = Math.min(inner * 0.55f, TextWidth.of(clock) + Kit.GAP);
                String player = TextWidth.escape(row.player());
                String detail = "[lightgray]" + TextWidth.escape(row.description()) + "[]";
                float left = inner - time - Kit.GAP;
                line.table(top -> {
                    if (width >= 500f) {
                        float symbol = Math.min(90f, left * 0.23f);
                        float name = (left - symbol) * 0.48f;
                        top.add(one("[white]" + player + "[]", name));
                        top.add(one(row.symbol(), symbol));
                        top.add(one(detail, left - name - symbol));
                    } else {
                        top.add(one("[white]" + player + "[]", left));
                    }
                    top.space(l -> l.width(Kit.GAP));
                    top.add(Kit.right(TextWidth.fit(clock, time), time));
                }).row();
                if (width < 500f) line.add(one(row.symbol() + "  " + detail, inner));
            })).row();
            if (selected) rows.add(detail(model, row, width, ctx, rollback)).row();
        }
    }

    private static VNode one(String value, float width) {
        return Ui.label(Text.raw(TextWidth.fit(value, width)), l -> l.width(width));
    }

    private static VNode detail(HistoryModel model, HistoryRow row, float width, RenderContext ctx, boolean rollback) {
        return Kit.card(width, (card, inner) -> {
            String title = TextWidth.escape(row.player() + " · " + row.block());
            card.add(Kit.text(TextWidth.breakWords(title, inner), inner)).row();
            String text = TextWidth.escape(model.detail(row));
            if (!text.isEmpty()) card.add(Kit.text(TextWidth.breakWords(text, inner), inner)).row();
            if (row.pid() != HistoryRow.NO_PID) {
                var copy = new Kit.Action(Iconc.copy + " " + t(ctx, "copy_pid", row.pid()), "history.copy");
                var preview = new Kit.Action(Iconc.undo + " " + ctx.t("admintools.rollback.title"), "history.rollback");
                card.add(Kit.bar(inner, rollback ? List.of(copy, preview) : List.of(copy))).row();
            }
            int parts = HistoryModel.parts(row);
            if (parts > 1) {
                card.add(Kit.pager(inner, (model.part() + 1) + " / " + parts,
                        model.part() == 0 ? null : "history.part.previous",
                        model.part() == parts - 1 ? null : "history.part.next", null));
            }
        });
    }

    private static void status(Ui.TableBuilder table, HistoryModel model, float width, RenderContext ctx) {
        var data = model.data();
        if (!data.rows().isEmpty()) {
            String message = data.busy() ? t(ctx, "loading") : data.failed() ? t(ctx, "failed")
                    : model.query().isEmpty() ? t(ctx, "loaded", data.rows().size())
                    : t(ctx, "found", model.matches().size(), data.rows().size());
            if (data.truncated()) message += " · " + t(ctx, "partial");
            table.add(Kit.centered("[lightgray]" + message + "[]", width)).row();
        }
        if (data.more()) table.add(Kit.bar(width, List.of(new Kit.Action(t(ctx, "more"), "history.more"))));
    }

    private static String t(RenderContext ctx, String key, Object... args) {
        return ctx.resolver().formatPositional("admintools.history." + key, args);
    }
}
