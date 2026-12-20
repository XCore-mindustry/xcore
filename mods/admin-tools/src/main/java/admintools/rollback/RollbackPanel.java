package admintools.rollback;

import admintools.client.ui.PanelSize;
import admintools.rollback.RollbackSession.View;
import arc.Core;
import mindustry.gen.Iconc;
import mindustry.ui.builder.MenuResult;
import org.xcore.protocol.packet.rollback.RollbackPackets.Kind;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Accent;
import org.xcore.ui.kit.Kit;
import org.xcore.ui.kit.TextWidth;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.RenderContext;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.xcore.protocol.packet.rollback.RollbackPackets.MAX_MINUTES;

final class RollbackPanel implements UiController<View, RollbackPanel.Event> {
    sealed interface Event {}
    record Refresh(View view) implements Event {}
    record Press(String action, String pid, int minutes) implements Event {}

    private final Supplier<PanelSize> size;
    private final Consumer<Press> action;

    RollbackPanel(Supplier<PanelSize> size, Consumer<Press> action) {
        this.size = size;
        this.action = action;
    }

    static String t(String key, Object... args) {
        return Core.bundle.format("admintools.rollback." + key, args);
    }

    static Accent accent(Kind kind) {
        return switch (kind) {
            case RESTORE -> Accent.GREEN;
            case REMOVE -> Accent.RED;
            case REPLACE -> Accent.ORANGE;
            case CONFIGURE -> Accent.BLUE;
            default -> Accent.GRAY;
        };
    }

    static String label(Kind kind) { return t(kind.name().toLowerCase(Locale.ROOT)); }

    @Override public Event parseEvent(MenuResult result) {
        return new Press(result.result, result.getString("rollback.pid", ""), (int) result.getFloat("rollback.minutes"));
    }

    @Override public UpdateResult<View> update(View model, Event event, ControllerContext context) {
        if (event instanceof Refresh next) return UpdateResult.rerender(next.view);
        return UpdateResult.of(model).effect(dispatcher -> action.accept((Press) event));
    }

    @Override public VNode render(View model, RenderContext context) {
        var panel = size.get();
        float width = panel.width();
        if (model.selection() != null && model.status().equals("preview")) {
            int changes = model.selection().selectedCount();
            return Ui.table(window -> {
                window.add(panel.list("rollback.preview", list -> preview(list, width, model))).row();
                window.add(Kit.bar(width, List.of(new Kit.Action(t("edit"), "edit"),
                        new Kit.Action("[accent]" + t("apply", changes), "apply", changes > 0 && !model.compare()))));
            });
        }
        return panel.list("rollback.list", list -> {
            switch (model.status()) {
                case "offline", "loading", "applying" -> list.add(Kit.note(width, t(model.status())));
                case "first", "second" -> {
                    list.add(Kit.note(width, t(model.status()))).row();
                    list.add(button("edit", width));
                }
                default -> setup(list, width, model);
            }
        });
    }

    private static void setup(Ui.TableBuilder list, float width, View model) {
        if (model.status().equals("done")) {
            list.add(Kit.feedback(width, t("done", model.applied(), model.requested()),
                    model.applied() == model.requested())).row();
        } else if (!model.status().equals("setup")) {
            list.add(Kit.note(width, t(model.status()))).row();
        }
        list.add(Kit.card(width, (card, inner) -> {
            card.add(Kit.text(t("player"), inner)).row();
            card.field("rollback.pid", f -> f.value(model.pid()).hint(Text.raw("#482")).maxLength(11)
                    .layout(l -> l.width(inner).height(Kit.FIELD_HEIGHT).padBottom(Kit.GAP))).row();
            card.add(Kit.text(t("period"), inner)).row();
            card.slider(1, MAX_MINUTES, 1, slider -> slider.id("rollback.minutes").defaultValue(model.minutes())
                    .layout(l -> l.width(inner).height(Kit.FIELD_HEIGHT)));
        })).row();
        list.add(Kit.button(new Kit.Action(Iconc.resize + " " +
                (model.area() == null ? t("pick") : t("area", model.area().size())), "pick"), width)).row();
        if (model.area() == null) list.add(Kit.note(width, t("hint"))).row();
        else list.add(Kit.bar(width, List.of(new Kit.Action("[accent]" + Iconc.eye + " " + t("show"), "show"))));
    }

    private static VNode button(String key, float width) {
        return Kit.button(new Kit.Action(t(key), key), width);
    }

    private static void preview(Ui.TableBuilder list, float width, View model) {
        var selection = model.selection();
        list.add(Kit.card(width, (card, inner) -> {
            card.add(Kit.text(TextWidth.fit("[white]" + TextWidth.escape(model.name()) + "[]", inner), inner)).row();
            card.add(Kit.text("[accent]#" + model.pid().replace("#", "") + "[]   " +
                    t("minutes", model.minutes()) + "   " + model.area().size(), inner));
        })).row();
        list.add(Kit.tabs(width, "rollback.compare", List.of(
                new Kit.Tab(Iconc.eye, t("before"), "before", Accent.GRAY, model.compare()),
                new Kit.Tab(Iconc.undo, t("after"), "after", Accent.GOLD, !model.compare())))).row();
        list.add(Kit.line(width, model.compare() ? Accent.GRAY : Accent.GOLD)).row();
        for (Kind kind : Kind.values()) {
            int total = selection.count(kind, false);
            if (total == 0) continue;
            int count = selection.count(kind, true);
            String color = "[#" + accent(kind).color() + "]";
            String icon = !kind.selectable() ? String.valueOf(Iconc.lock)
                    : count == total ? String.valueOf(Iconc.ok) : count > 0 ? "–" : " ";
            list.add(Kit.row("kind." + kind.name(), width, false, kind.selectable(), (row, inner) -> {
                float number = kind.selectable() && count != total ? 96f : 52f;
                row.add(Kit.text(color + icon + "[]", 28f));
                row.add(Kit.text(label(kind), inner - 28f - number));
                row.add(Kit.right(color + (kind.selectable() && count != total ? count + "/" : "") + total, number));
            })).row();
        }
        list.add(button("repair", width)).row();
        list.add(Kit.note(width, t("tap"))).row();
    }
}
