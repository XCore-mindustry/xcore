package admintools.ui.components;

import admintools.client.ui.Skin;
import arc.Core;
import arc.scene.actions.Actions;
import arc.scene.event.Touchable;
import arc.scene.ui.Label;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;
import arc.scene.ui.layout.WidgetGroup;
import org.xcore.ui.kit.Accent;
import org.xcore.ui.kit.Kit;

/** Non-blocking notices in the corner, drawn like the Kit's feedback band. */
public class ToastManager {
    private static final WidgetGroup root = new WidgetGroup();
    private static final Table container = new Table();
    private static boolean installed = false;

    public static void install() {
        if (installed || Core.scene == null) return;
        root.setFillParent(true);
        root.touchable = Touchable.childrenOnly;

        container.setFillParent(true);
        container.top().right();
        container.margin(40f, 12f, 12f, 12f);
        root.addChild(container);

        Core.scene.add(root);
        installed = true;
    }

    private static void show(String message, String band) {
        if (!installed) install();

        Table toast = new Table();
        toast.background(Skin.band(band));
        toast.margin(Kit.BAND_MARGIN, Kit.PAD, Kit.BAND_MARGIN, Kit.PAD);
        toast.touchable = Touchable.enabled;

        Label label = new Label(message);
        label.setWrap(true);
        toast.add(label).minWidth(0f).growX();
        toast.clicked(toast::remove);

        toast.color.a = 0f;
        toast.actions(Actions.fadeIn(0.2f), Actions.delay(3.5f), Actions.fadeOut(0.3f), Actions.remove());
        container.add(toast).width(Math.min(360f, Core.scene.getWidth() / Scl.scl() - 24f))
                .padBottom(Kit.TAB_GAP).right().row();
    }

    public static void info(String message) {
        show(message, Kit.HEADER);
    }

    public static void success(String message) {
        show(message, Kit.SUCCESS);
    }

    public static void warn(String message) {
        show(message, Accent.ORANGE.band());
    }

    public static void error(String message) {
        show(message, Kit.ERROR);
    }
}
