package admintools.ui.window;

import admintools.client.ui.Skin;
import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.input.KeyCode;
import arc.scene.Element;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.event.Touchable;
import arc.scene.ui.Image;
import arc.scene.ui.ImageButton;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import mindustry.Vars;
import mindustry.gen.Icon;
import mindustry.gen.Tex;
import org.xcore.ui.kit.Kit;

/**
 * A draggable, resizable, collapsible window. It draws its {@link WindowLayout} and turns gestures into the
 * layout's pure operations; {@link WindowManager} saves the result and decides focus. A window is open when its
 * state says so, and only then is it visible.
 */
public class FloatingWindow extends Table {
    static final float TITLE = 38f;
    private static final long DOUBLE_TAP_MS = 300;

    public final WindowSpec spec;
    private final WindowManager manager;
    private final Table titleBar = new Table(), contentArea = new Table(), bottomBar = new Table();
    private final Image line = new Image(Tex.whiteui);
    private final ImageButton collapseButton, close;
    private final Grip grip = new Grip();
    private final Color accent;
    private WindowState state;
    private WindowLayout layout;
    private boolean rowsCollapsed, focused;

    FloatingWindow(WindowSpec spec, WindowManager manager) {
        this.spec = spec;
        this.manager = manager;
        accent = Skin.color(spec.accent().color());
        touchable = Touchable.enabled;
        visible = false;
        background(Skin.window());

        // The same header as the plugin's menus: a band, the title in white, a line in the window's colour.
        titleBar.background(Skin.header());
        titleBar.margin(4f, 10f, 4f, 4f);
        if (spec.icon() != null) titleBar.image(spec.icon()).size(20f).color(accent).padRight(8f);
        titleBar.add(spec.title()).color(Color.white).growX().left().minWidth(0f).ellipsis(true);
        if (spec.collapsible()) {
            collapseButton = new ImageButton(Icon.upOpen, new ImageButton.ImageButtonStyle(Skin.GLYPH));
            collapseButton.clicked(this::toggleCollapse);
            titleBar.add(collapseButton).size(30f).padRight(Kit.TAB_GAP);
        } else {
            collapseButton = null;
        }
        close = new ImageButton(Icon.cancel, Skin.GLYPH);
        close.clicked(this::hide);
        titleBar.add(close).size(30f);

        contentArea.margin(10f, 10f, 4f, 10f);
        contentArea.top().left();
        rows();
        setFocused(false);
        listen();
    }

    public Table getContent() {
        return contentArea;
    }

    public boolean isOpen() {
        return state != null && state.open();
    }

    public boolean isCollapsed() {
        return layout != null && layout.collapsed();
    }

    /** Where the window is now, in UI units. */
    public WindowLayout geometry() {
        return layout;
    }

    public void show() {
        if (!isOpen()) {
            state = state.opened(true);
            layout = state.resolve(manager.screen(), spec, header());
            apply();
            manager.save(this);
        }
        manager.focus(this);
    }

    public void hide() {
        if (!isOpen()) return;
        state = state.opened(false);
        apply();
        manager.closed(this);
        manager.save(this);
    }

    public void toggle() {
        if (isOpen()) hide();
        else show();
    }

    public void toggleCollapse() {
        setCollapsed(!isCollapsed());
    }

    /** The title bar stays where it is; an expanded window that would leave the screen moves up. */
    public void setCollapsed(boolean collapsed) {
        if (!spec.collapsible() || collapsed == isCollapsed()) return;
        commit(layout.collapsed(collapsed).fit(manager.screen(), spec, header()), false);
    }

    /** Puts the window's bottom left corner here, in UI units. */
    public void moveTo(float left, float bottom) {
        commit(layout.moved(left - layout.left(), bottom - layout.bottom(header())).fit(manager.screen(), spec, header()),
                false);
    }

    /** Gives the window this expanded size, in UI units, keeping its title bar in place. */
    public void resizeTo(float width, float height) {
        var next = new WindowLayout(layout.left(), layout.top(), width, height, layout.collapsed());
        commit(next.fit(manager.screen(), spec, header()), true);
    }

    /** The height of the title bar and its line, inside the pane's frame: all a collapsed window shows. */
    float header() {
        return TITLE + Kit.LINE + (getMarginTop() + getMarginBottom()) / Scl.scl(1f);
    }

    WindowState state() {
        return state;
    }

    void restore(WindowState saved) {
        state = saved;
        relayout();
    }

    /** Places the window from its state, after a restore or when the screen changed. */
    void relayout() {
        layout = state.resolve(manager.screen(), spec, header());
        apply();
    }

    void setFocused(boolean value) {
        focused = value;
        // The window in front keeps its full colour; the others fade to the colour's dark band.
        line.setColor(value ? accent : Skin.color(spec.accent().band()));
    }

    private void commit(WindowLayout next, boolean sized) {
        var screen = manager.screen();
        layout = next;
        state = (sized ? state.sized(next, screen, header()) : state.at(next, screen, header()))
                .collapsed(next.collapsed());
        apply();
        manager.save(this);
    }

    private void apply() {
        visible = isOpen();
        if (layout == null) return;
        if (rowsCollapsed != layout.collapsed()) rows();
        float scale = Scl.scl(1f), header = header();
        setBounds(layout.left() * scale, layout.bottom(header) * scale, layout.width() * scale,
                layout.visibleHeight(header) * scale);
        if (collapseButton != null) collapseButton.getStyle().imageUp = layout.collapsed() ? Icon.downOpen : Icon.upOpen;
        invalidateHierarchy();
    }

    /** A collapsed window has only its header, so the pane's frame wraps the header and nothing else. */
    private void rows() {
        rowsCollapsed = layout != null && layout.collapsed();
        clearChildren();
        add(titleBar).growX().height(TITLE).row();
        add(line).growX().height(Kit.LINE).row();
        if (!rowsCollapsed) {
            // The panel inside renders for the width it is given, so the cell may be narrower than the last render.
            add(contentArea).grow().minSize(0f).row();
            add(bottomBar).growX().height(8f);
        }
        if (spec.resizable()) addChild(grip);
    }

    @Override
    public void layout() {
        super.layout();
        float size = Scl.scl(grip.touch), outside = Scl.scl(grip.outside);
        grip.visible = !isCollapsed();
        grip.setBounds(width - size + outside, -outside, size, size);
        grip.toFront();
    }

    private void listen() {
        // Any touch on the window brings it to the front without taking the touch from its children.
        addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button) {
                manager.focus(FloatingWindow.this);
                return false;
            }
        });
        titleBar.addListener(new Drag() {
            long lastTap;

            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button) {
                // The title's buttons keep their own taps: no drag and no double tap through them.
                if (inside(event.targetActor, close) || inside(event.targetActor, collapseButton)) return false;
                if (!super.touchDown(event, x, y, pointer, button)) return false;
                long now = Time.millis();
                if (now - lastTap < DOUBLE_TAP_MS) {
                    lastTap = 0;
                    start = null;
                    toggleCollapse();
                } else {
                    lastTap = now;
                }
                return true;
            }

            @Override
            WindowLayout dragged(WindowLayout from, float dx, float dy) {
                var moved = from.moved(dx, dy);
                // Shift places a window freely on a desktop.
                if (!Core.input.shift()) moved = moved.snapped(manager.screen(), manager.neighbours(FloatingWindow.this),
                        header());
                return moved.fit(manager.screen(), spec, header());
            }

            @Override
            void released(WindowLayout last) {
                commit(last, false);
            }
        });
        grip.addListener(new Drag() {
            @Override
            WindowLayout dragged(WindowLayout from, float dx, float dy) {
                return from.resized(dx, dy, spec).fit(manager.screen(), spec, header());
            }

            @Override
            void released(WindowLayout last) {
                commit(last, true);
            }
        });
    }

    /** A drag in UI units from where the gesture started, so snapping never makes the window stick. */
    private abstract class Drag extends InputListener {
        WindowLayout start;
        private float startX, startY;

        @Override
        public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button) {
            if (pointer != 0 || layout == null) return false;
            manager.focus(FloatingWindow.this);
            start = layout;
            startX = event.stageX;
            startY = event.stageY;
            return true;
        }

        @Override
        public void touchDragged(InputEvent event, float x, float y, int pointer) {
            if (start == null) return;
            float scale = Scl.scl(1f);
            layout = dragged(start, (event.stageX - startX) / scale, (event.stageY - startY) / scale);
            apply();
        }

        @Override
        public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button) {
            if (start == null) return;
            start = null;
            released(layout);
        }

        abstract WindowLayout dragged(WindowLayout from, float dx, float dy);

        abstract void released(WindowLayout last);
    }

    /** The corner handle. Its touch area is larger than its mark and reaches past the frame, away from content. */
    private final class Grip extends Element {
        /** A finger needs a larger target than a mouse. */
        final float touch = Vars.mobile ? 36f : 22f, outside = touch / 3f;

        Grip() {
            touchable = Touchable.enabled;
        }

        @Override
        public void draw() {
            float alpha = parentAlpha * (focused ? 0.8f : 0.5f);
            Draw.color(accent.r, accent.g, accent.b, alpha);
            Lines.stroke(Scl.scl(1.5f));
            // The mark sits in the window's own corner, inside the frame.
            float right = x + width - Scl.scl(outside), bottom = y + Scl.scl(outside);
            for (float size : new float[]{10f, 6f}) {
                Lines.line(right - Scl.scl(size), bottom, right, bottom + Scl.scl(size));
            }
            Draw.color();
        }
    }

    /**
     * The pane is translucent so the world shows through. A window below would show through too, so the part
     * that it covers is filled solid first.
     */
    @Override
    protected void drawBackground(float x, float y) {
        if (parent != null) {
            var siblings = parent.getChildren();
            for (int i = 0, self = siblings.indexOf(this, true); i < self; i++) {
                if (!(siblings.get(i) instanceof FloatingWindow below) || !below.visible) continue;
                // Siblings share the parent's coordinates; x and y are where this window is drawn.
                float left = Math.max(this.x, below.x), right = Math.min(this.x + width, below.x + below.width);
                float bottom = Math.max(this.y, below.y), top = Math.min(this.y + height, below.y + below.height);
                if (left >= right || bottom >= top) continue;
                Draw.color(0f, 0f, 0f, color.a * parentAlpha);
                Fill.crect(x + left - this.x, y + bottom - this.y, right - left, top - bottom);
            }
            Draw.color();
        }
        super.drawBackground(x, y);
    }

    private static boolean inside(Element target, Element button) {
        return target != null && button != null && target.isDescendantOf(button);
    }
}
