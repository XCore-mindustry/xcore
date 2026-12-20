package admintools.portal;

import admintools.client.ui.PanelSize;
import admintools.portal.PortalDiscovery.Snapshot;
import mindustry.gen.Iconc;
import mindustry.ui.builder.MenuResult;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Kit;
import org.xcore.ui.kit.TextWidth;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.RenderContext;
import org.xcore.ui.runtime.SlotKey;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

final class PortalController implements UiController<Snapshot, PortalController.Event> {
    static final SlotKey<?> RESULTS = SlotKey.of("portal/results");
    private static final String CONNECT = "portal.connect.";
    private final Supplier<PanelSize> size;
    private final Runnable refresh;
    private final IntConsumer connect;

    sealed interface Event {}
    record Refresh(Snapshot data) implements Event {}
    record Connect(int port) implements Event {}
    enum Action implements Event { REFRESH }

    PortalController(Supplier<PanelSize> size, Runnable refresh, IntConsumer connect) {
        this.size = size;
        this.refresh = refresh;
        this.connect = connect;
    }

    @Override
    public Event parseEvent(MenuResult result) {
        if (result.result.equals("portal.refresh")) return Action.REFRESH;
        if (!result.result.startsWith(CONNECT)) return null;
        try {
            return new Connect(Integer.parseInt(result.result.substring(CONNECT.length())));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @Override
    public UpdateResult<Snapshot> update(Snapshot model, Event event, ControllerContext context) {
        if (event instanceof Refresh next) return UpdateResult.patch(next.data(), RESULTS);
        if (event instanceof Connect target) {
            // Rows are keyed by port, so an answer that arrived after the tap cannot redirect it.
            boolean listed = model.servers().stream().anyMatch(server -> server.port() == target.port());
            return listed ? UpdateResult.of(model).effect(d -> connect.accept(target.port())) : UpdateResult.of(model);
        }
        return UpdateResult.of(model).effect(d -> refresh.run());
    }

    @Override
    public VNode render(Snapshot model, RenderContext ctx) {
        float width = size.get().width();
        return Ui.table(window -> window.slot(RESULTS, slot -> {
            slot.layout(l -> l.grow());
            slot.add(Ui.table(results -> {
                results.layout(l -> l.grow());
                results.add(Ui.table(bar -> {
                    bar.layout(l -> l.padBottom(Kit.TAB_GAP));
                    // A glyph like the Kit pager's refresh: a worded button wraps in Russian at this width.
                    float label = width - Kit.GLYPH_BUTTON - Kit.GAP;
                    bar.add(one("[lightgray]" + status(model, ctx) + "[]", label));
                    bar.space(l -> l.width(Kit.GAP));
                    bar.add(Kit.button(new Kit.Action("[sky]" + Iconc.refresh + "[]", "portal.refresh"),
                            Kit.GLYPH_BUTTON));
                })).row();
                results.add(size.get().list("portal.scroll", list -> rows(list, model, width, ctx))).row();
            }));
        }));
    }

    private static String status(Snapshot model, RenderContext ctx) {
        if (!model.servers().isEmpty()) return t(ctx, "online", model.servers().size());
        return t(ctx, model.searching() ? "searching" : "empty");
    }

    private static void rows(Ui.TableBuilder list, Snapshot model, float width, RenderContext ctx) {
        if (model.servers().isEmpty()) {
            list.add(Kit.note(width, t(ctx, model.searching() ? "searching" : "empty"))).row();
            if (!model.searching()) {
                list.add(Kit.bar(width, List.of(new Kit.Action(t(ctx, "refresh"), "portal.refresh"))));
            }
            return;
        }
        for (var server : model.servers()) {
            list.add(Kit.row(CONNECT + server.port(), width, false, true, (row, inner) -> {
                String metrics = "[accent]" + server.port() + "[]  [lightgray]" + t(ctx, "players", server.players())
                        + "  " + server.ping() + "ms[]";
                String name = "[white]" + TextWidth.escape(server.name()) + "[]";
                float right = Math.min(inner * 0.6f, TextWidth.of(metrics) + Kit.GAP);
                if (width >= 400f) {
                    row.add(one(name, inner - right));
                    row.add(Kit.right(TextWidth.fit(metrics, right), right));
                } else {
                    row.add(one(name, inner)).row();
                    row.add(one(metrics, inner));
                }
            })).row();
        }
    }

    private static VNode one(String value, float width) {
        return Ui.label(Text.raw(TextWidth.fit(value, width)), l -> l.width(width));
    }

    private static String t(RenderContext ctx, String key, Object... args) {
        return ctx.resolver().formatPositional("admintools.portal." + key, args);
    }
}
