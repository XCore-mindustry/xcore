package admintools.ui.window;

import admintools.auth.AuthWindow;
import admintools.ui.window.WindowLayout.Area;
import admintools.ui.window.WindowLayout.Box;
import arc.Core;
import arc.func.Cons;
import arc.input.KeyCode;
import arc.scene.Element;
import arc.scene.Scene;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.event.Touchable;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.WidgetGroup;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Owns the windows and the dock: the screen they share, which one is in front, saving, hotkeys and "hide all".
 * Every window is placed from its saved state as soon as it is created; a changed screen places them again.
 */
public class WindowManager extends InputListener {
    private final WidgetGroup root = new WidgetGroup();
    private final List<FloatingWindow> windows = new ArrayList<>();
    private final Map<String, FloatingWindow> byId = new HashMap<>();
    private final Map<KeyCode, String> hotkeys = new HashMap<>();
    private final WindowStore store = new WindowStore(Core.settings);
    private final QuickDock dock;
    private FloatingWindow focused;
    private Area screen = measure();
    private boolean hideAll;

    public WindowManager(AuthWindow auth) {
        root.setFillParent(true);
        root.touchable = Touchable.childrenOnly;
        root.visibility = () -> !hideAll;
        root.update(this::track);
        dock = new QuickDock(this, auth);
        root.addChild(dock);
    }

    /** Once every window is created. */
    public void install(Scene scene) {
        dock.restore(store);
        scene.addListener(this);
        scene.add(root);
    }

    public FloatingWindow createWindow(WindowSpec spec, Cons<FloatingWindow> builder) {
        var window = new FloatingWindow(spec, this);
        builder.get(window);
        windows.add(window);
        byId.put(spec.id(), window);
        root.addChild(window);
        dock.registerWindow(window);
        float header = window.header();
        var saved = store.window(spec, screen, header);
        window.restore(saved != null ? saved
                : WindowState.of(WindowLayout.initial(spec, screen, windows.size() - 1, header), false, screen, header));
        if (window.isOpen()) focus(window);
        dock.toFront();
        return window;
    }

    /** Lies under every window and the dock: for map overlays that take touches only where windows do not. */
    public void underlay(Element element) {
        root.addChildAt(0, element);
    }

    public FloatingWindow getWindow(String id) {
        return byId.get(id);
    }

    public void toggle(String id) {
        var window = byId.get(id);
        if (window != null) window.toggle();
    }

    public void bindHotkey(KeyCode key, String windowId) {
        hotkeys.put(key, windowId);
    }

    public QuickDock getDock() {
        return dock;
    }

    public void setHideAll(boolean hide) {
        hideAll = hide;
    }

    public boolean isHideAll() {
        return hideAll;
    }

    /** The screen in UI units. */
    Area screen() {
        return screen;
    }

    /** The outlines of the open windows other than this one. */
    List<Box> openWindows(FloatingWindow except) {
        var result = new ArrayList<Box>();
        for (var window : windows) {
            if (window != except && window.isOpen()) result.add(window.geometry().box(window.header()));
        }
        return result;
    }

    /** What a window snaps to: the other open windows and the dock. */
    List<Box> neighbours(FloatingWindow self) {
        var result = openWindows(self);
        if (dock.box() != null) result.add(dock.box());
        return result;
    }

    void save(FloatingWindow window) {
        store.save(window.spec.id(), window.state());
    }

    void save(QuickDock dock) {
        store.save(QuickDock.ID, dock.state());
    }

    void focus(FloatingWindow window) {
        if (!window.isOpen()) return;
        if (focused != null && focused != window) focused.setFocused(false);
        focused = window;
        window.toFront();
        window.setFocused(true);
        dock.toFront();
    }

    /** A closed window lets go of input, and the next open window in front gets the focus. */
    void closed(FloatingWindow window) {
        var scene = Core.scene;
        if (scene != null) {
            var scroll = scene.getScrollFocus();
            if (scroll != null && scroll.isDescendantOf(window)) scene.setScrollFocus(null);
            var keyboard = scene.getKeyboardFocus();
            if (keyboard != null && keyboard.isDescendantOf(window)) scene.setKeyboardFocus(null);
        }
        if (focused != window) return;
        window.setFocused(false);
        focused = null;
        var children = root.getChildren();
        for (int i = children.size - 1; i >= 0; i--) {
            if (children.get(i) instanceof FloatingWindow next && next.isOpen()) {
                focus(next);
                return;
            }
        }
    }

    /** Runs every frame while the windows are shown. */
    private void track() {
        var current = measure();
        if (current.width() > 0f && current.height() > 0f && !current.equals(screen)) {
            screen = current;
            for (var window : windows) window.relayout();
            dock.relayout();
        }
        // A scroll pane keeps the wheel while the pointer is over the world; give the wheel back to the game.
        var scene = Core.scene;
        var scroll = scene.getScrollFocus();
        if (scroll != null && scroll.isDescendantOf(root)) {
            var hover = scene.getHoverElement();
            if (hover == null || !hover.isDescendantOf(root)) scene.setScrollFocus(null);
        }
    }

    private static Area measure() {
        float scale = Scl.scl(1f);
        var scene = Core.scene;
        float width = scene != null && scene.getWidth() > 0f ? scene.getWidth() : Core.graphics.getWidth();
        float height = scene != null && scene.getHeight() > 0f ? scene.getHeight() : Core.graphics.getHeight();
        return new Area(width / scale, height / scale);
    }

    @Override
    public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button) {
        // A touch on the world takes scroll and keyboard focus away from the windows.
        var target = event.targetActor;
        if (target == null || !target.isDescendantOf(root)) {
            var scroll = Core.scene.getScrollFocus();
            if (scroll != null && scroll.isDescendantOf(root)) Core.scene.setScrollFocus(null);
            var keyboard = Core.scene.getKeyboardFocus();
            if (keyboard != null && keyboard.isDescendantOf(root)) Core.scene.setKeyboardFocus(null);
        }
        return false;
    }

    @Override
    public boolean keyDown(InputEvent event, KeyCode key) {
        // Ctrl with a letter, never while typing.
        if (Core.scene.getKeyboardFocus() instanceof TextField || !Core.input.ctrl()) return false;
        String id = hotkeys.get(key);
        if (id == null) return false;
        toggle(id);
        return true;
    }
}
