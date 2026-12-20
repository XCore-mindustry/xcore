package admintools.client.ui;

import arc.Core;
import arc.input.KeyCode;
import arc.scene.ui.Dialog;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;
import mindustry.ui.Styles;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.kit.Accent;
import org.xcore.ui.kit.Kit;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.runtime.UiController;

/** Arc handles modal focus and Back. The entire visible window is built by the common kit. */
public final class LocalModal<M, E> {
    private final Dialog dialog = new Dialog("", Styles.defaultDialog);
    private final LocalGateway<M, E> gateway;
    private boolean hiding;

    public LocalModal(UiController<M, E> controller, M initial, E cancel, Runnable onClosed) {
        var host = new Table();
        dialog.clearChildren();
        dialog.setBackground(null);
        dialog.margin(0);
        dialog.setFillParent(true);
        dialog.setMovable(false);
        dialog.add(host).minHeight(0).pad(Kit.GAP);
        gateway = new LocalGateway<>(host, controller, initial, () -> {
            if (!hiding && dialog.isShown()) dialog.hide(null);
            onClosed.run();
        });
        dialog.resized(gateway::resize);
        dialog.keyDown(key -> {
            if (key == KeyCode.escape || key == KeyCode.back) gateway.session().dispatch(cancel);
        });
        dialog.hidden(() -> {
            hiding = true;
            gateway.session().dispatch(cancel);
        });
    }

    public LocalGateway<M, E> gateway() {
        return gateway;
    }

    public void show() {
        gateway.session().open();
        dialog.show();
    }

    public static Screen screen() {
        return screen(Core.scene.root.getWidth() / Scl.scl());
    }

    public static Screen screen(float available) {
        float card = Math.min(Screen.NARROW.card(), available - 2 * (Kit.GAP + Kit.MARGIN));
        return new Screen("form", 1, Math.max(1f, card));
    }

    public static void header(Ui.TableBuilder window, float width, Accent accent, String title, String close) {
        window.add(Ui.table(row -> {
            row.background("whiteui").layout(l -> l.width(width).color(Kit.HEADER));
            row.add(Kit.header(width - Kit.BUTTON_HEIGHT, "[white]" + title + "[]"));
            row.button(Text.raw(String.valueOf(mindustry.gen.Iconc.cancel)), close,
                    b -> b.style("flatTogglet").size(Kit.BUTTON_HEIGHT));
        })).row();
        window.add(Kit.line(width, accent)).row();
    }
}
