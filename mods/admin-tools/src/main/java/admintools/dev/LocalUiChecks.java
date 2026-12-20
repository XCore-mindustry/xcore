package admintools.dev;

import admintools.client.ui.LocalGateway;
import arc.Core;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.Log;
import mindustry.ui.builder.MenuResult;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Kit;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.Dispatcher;
import org.xcore.ui.runtime.SlotKey;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.ArrayList;
import java.util.List;

/** Exercises real Arc listeners, focus and UiTreeBuilder's per-build form map. */
final class LocalUiChecks implements UiController<Integer, Integer> {
    private static final SlotKey<?> ROWS = SlotKey.of("sample/rows");
    private static final SlotKey<?> COUNT = SlotKey.of("sample/count");
    private int clicks;
    private int renders;
    private boolean capturedRemovedField;

    static void run() {
        var scene = new Table();
        scene.setFillParent(true);
        Core.scene.add(scene);
        var test = new LocalUiChecks();
        var left = new Table();
        var right = new Table();
        scene.add(left).pad(4);
        scene.add(right).pad(4);
        var a = new LocalGateway<>(left, test, 0, left::remove);
        a.session().open();
        for (int i = 0; i < 20; i++) {
            var b = new LocalGateway<>(right, test, 0, right::remove);
            b.session().open();
            var old = b.find("row");
            b.dismissed();
            old.fireClick();
            check(!b.session().isActive() && right.getChildren().isEmpty(), "window cleanup");
        }
        var b = new LocalGateway<>(right, test, 0, right::remove);
        b.session().open();
        check(test.clicks == 0 && a.session().isActive(), "independent sessions");

        var field = (TextField) a.find("filter");
        field.setText("abcde");
        field.setCursorPosition(3);
        field.requestKeyboard();
        var first = a.find("row");
        first.fireClick();
        var second = a.find("row");
        second.fireClick();
        first.fireClick();
        second.fireClick();
        check(test.clicks == 2 && a.find("filter") == field && a.find("removed") == null, "patch listeners");
        a.find("submit").fireClick();
        check(!test.capturedRemovedField && test.clicks == 3, "stale build context");
        a.resize();
        var restored = (TextField) a.find("filter");
        check(restored != field && restored.hasKeyboard() && restored.getCursorPosition() == 3
                && restored.getText().equals("abcde"), "draft restoration");

        List<Dispatcher<Integer>> loads = new ArrayList<>();
        b.session().run("load", loads::add);
        b.session().run("load", loads::add);
        check(loads.get(1).dispatch(9) && !loads.get(0).dispatch(8) && b.session().model() == 9, "late effect");
        b.detach();
        check(!loads.get(1).dispatch(10) && !b.session().isActive(), "effect after reset");

        int before = test.renders;
        a.find(ROWS.path()).remove();
        a.find(COUNT.path()).remove();
        a.session().dispatch(7);
        Core.app.post(() -> {
            check(test.renders == before + 2 && test.clicks == 3 && a.session().model() == 7
                    && a.find("row") != null, "coalesced recovery");
            check(((TextField) a.find("filter")).getText().equals("abcde"), "recovery draft");
            Log.info("[AdminTools] Local UI checks passed");
        });
    }

    private static void check(boolean success, String step) {
        if (!success) throw new AssertionError("Local UI: " + step);
    }

    @Override
    public VNode render(Integer model) {
        renders++;
        return Kit.window(w -> {
            w.add(Kit.header(300f, "AdminTools")).row();
            w.field("filter", f -> f.width(300)).row();
            w.slot(ROWS, rows -> {
                if (model == 0) rows.field("removed", f -> f.value("initial")).row();
                rows.button(Text.raw("Row " + model), "click", button -> button.id("row").width(300));
            }).row();
            w.slot(COUNT, count -> count.label(Text.raw("#" + model))).row();
            w.button(Text.raw("Submit"), "submit", button -> button.id("submit").width(300));
        });
    }

    @Override
    public Integer parseEvent(MenuResult result) {
        if (result.is("submit")) capturedRemovedField = result.values.containsKey("removed");
        return ++clicks;
    }

    @Override
    public UpdateResult<Integer> update(Integer model, Integer event, ControllerContext context) {
        return UpdateResult.patch(event, ROWS, COUNT);
    }
}
