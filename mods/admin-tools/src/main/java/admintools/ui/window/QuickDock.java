package admintools.ui.window;

import admintools.auth.AuthSnapshot.Mode;
import admintools.auth.AuthWindow;
import admintools.client.ui.Skin;
import admintools.input.FreeCamController;
import admintools.ui.window.WindowLayout.Area;
import admintools.ui.window.WindowLayout.Box;
import arc.Core;
import arc.graphics.Color;
import arc.input.KeyCode;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.event.Touchable;
import arc.scene.style.Drawable;
import arc.scene.ui.ImageButton;
import arc.scene.ui.ImageButton.ImageButtonStyle;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;
import mindustry.gen.Icon;
import mindustry.graphics.Pal;
import mindustry.ui.Styles;
import org.xcore.ui.kit.Accent;

/**
 * The bar of buttons for the windows, sign-in and the free camera. It folds into a handle and one button. It is
 * placed like a window, by its share of the free space, so it keeps its corner or edge when the screen turns.
 */
public class QuickDock extends Table {
    static final String ID = "dock";
    private final WindowManager manager;
    private final Table items = new Table();
    private WindowState state;
    private WindowLayout layout;
    private boolean collapsed;

    QuickDock(WindowManager manager, AuthWindow auth) {
        this.manager = manager;
        touchable = Touchable.enabled;
        background(Skin.window());
        margin(4f, 8f, 4f, 8f);
        items.left();
        authButton(auth);
        cameraButton();
        rebuild();
        // A button that appears or hides changes the size. The dock grows from its share of the free space, so one
        // by an edge stays by it and a centered one stays centered.
        update(() -> {
            if (layout != null && (Math.abs(prefWidth() - layout.width()) > 0.5f
                    || Math.abs(prefHeight() - layout.height()) > 0.5f)) relayout();
        });
    }

    public boolean isCollapsed() {
        return collapsed;
    }

    public void toggleCollapse() {
        collapsed = !collapsed;
        rebuild();
        if (state == null) return;
        state = state.collapsed(collapsed);
        relayout();
        manager.save(this);
    }

    void registerWindow(FloatingWindow window) {
        var accent = Skin.color(window.spec.accent().color());
        var button = glyph(window.spec.icon() != null ? window.spec.icon() : Icon.admin);
        button.update(() -> button.getStyle().imageUpColor = window.isOpen() ? accent : Color.lightGray);
        button.clicked(window::toggle);
        items.add(button).size(30f).pad(0f, 3f, 0f, 3f);
        pack();
    }

    /** After every window registered its button, so the dock has its final size. */
    void restore(WindowStore store) {
        var saved = store.dock(manager.screen(), this::shape);
        pack();
        // By default the dock hangs from the middle of the top edge.
        state = saved != null ? saved : new WindowState(0.5f, 1f, prefWidth(), prefHeight(), true, false);
        if (state.collapsed() != collapsed) {
            collapsed = state.collapsed();
            rebuild();
        }
        relayout();
    }

    private Area shape(boolean folded) {
        if (collapsed != folded) {
            collapsed = folded;
            rebuild();
        }
        pack();
        return new Area(prefWidth(), prefHeight());
    }

    /** Places the dock from its state, at its current size. */
    void relayout() {
        if (state == null) return;
        var sized = new WindowState(state.x(), state.y(), prefWidth(), prefHeight(), true, false);
        place(sized.resolve(manager.screen(), spec(), prefHeight()));
    }

    WindowState state() {
        return state;
    }

    /** Null until the dock is placed. */
    Box box() {
        return layout == null ? null : layout.box(layout.height());
    }

    private void place(WindowLayout next) {
        layout = next.fit(manager.screen(), spec(), next.height());
        float scale = Scl.scl(1f);
        setBounds(layout.left() * scale, layout.bottom(layout.height()) * scale, layout.width() * scale,
                layout.height() * scale);
    }

    /** The dock is exactly as large as its buttons. */
    private WindowSpec spec() {
        return new WindowSpec(ID, "", null, Accent.GRAY, prefWidth(), prefHeight(), prefWidth(), prefHeight(), false,
                false);
    }

    private float prefWidth() {
        return getPrefWidth() / Scl.scl(1f);
    }

    private float prefHeight() {
        return getPrefHeight() / Scl.scl(1f);
    }

    private void rebuild() {
        clearChildren();
        var handle = new ImageButton(Icon.move, new ImageButtonStyle(Styles.clearNonei));
        handle.getStyle().imageUpColor = Color.gray;
        handle.addListener(new Drag());
        add(handle).size(28f).padRight(6f);
        if (collapsed) {
            var expand = glyph(Icon.rightOpen);
            expand.getStyle().imageUpColor = Pal.accent;
            expand.clicked(this::toggleCollapse);
            add(expand).size(28f);
        } else {
            var fold = glyph(Icon.leftOpen);
            fold.clicked(this::toggleCollapse);
            add(items);
            add(fold).size(28f).padLeft(6f);
        }
        pack();
    }

    private void authButton(AuthWindow auth) {
        var button = glyph(Icon.lock);
        button.clicked(auth::show);
        button.update(() -> {
            boolean admin = auth.mode() == Mode.ADMIN;
            button.getStyle().imageUp = admin ? Icon.admin : Icon.lock;
            button.getStyle().imageUpColor = admin ? Pal.accent : Color.lightGray;
        });
        items.add(button).size(30f).pad(0f, 3f, 0f, 3f).visible(() -> auth.mode() != Mode.OFFLINE);
    }

    private void cameraButton() {
        var camera = FreeCamController.get();
        var button = glyph(Icon.eye);
        button.clicked(camera::toggle);
        button.update(() -> button.getStyle().imageUpColor = camera.isActive() ? Pal.accent : Color.lightGray);
        items.add(button).size(30f).pad(0f, 3f, 0f, 3f).visible(camera::isSupported);
    }

    /** Every button has a style of its own, because each colours its glyph by its state. */
    private static ImageButton glyph(Drawable icon) {
        return new ImageButton(icon, new ImageButtonStyle(Skin.GLYPH));
    }

    /** Moves the dock from where the drag started; it snaps to the screen edges and to open windows. */
    private final class Drag extends InputListener {
        private WindowLayout start;
        private float startX, startY;

        @Override
        public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button) {
            if (pointer != 0 || layout == null) return false;
            start = layout;
            startX = event.stageX;
            startY = event.stageY;
            return true;
        }

        @Override
        public void touchDragged(InputEvent event, float x, float y, int pointer) {
            if (start == null) return;
            float scale = Scl.scl(1f);
            var moved = start.moved((event.stageX - startX) / scale, (event.stageY - startY) / scale);
            if (!Core.input.shift()) moved = moved.snapped(manager.screen(), manager.openWindows(null), moved.height());
            place(moved);
        }

        @Override
        public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button) {
            if (start == null) return;
            start = null;
            state = state.at(layout, manager.screen(), layout.height());
            manager.save(QuickDock.this);
        }
    }
}
