package admintools.ui.window;

import admintools.client.ui.Skin;
import arc.Core;
import arc.func.Cons;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.input.KeyCode;
import arc.math.Mathf;
import arc.scene.Element;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.event.Touchable;
import arc.graphics.Color;
import arc.scene.ui.Image;
import arc.scene.ui.ImageButton;
import arc.scene.ui.Label;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import mindustry.gen.Icon;
import mindustry.gen.Tex;
import org.xcore.ui.kit.Kit;

/**
 * A modern, draggable, resizable floating window for Arc UI with automatic position & size persistence.
 */
public class FloatingWindow extends Table {
    public final WindowSpec spec;

    protected final Table titleBar = new Table();
    protected final Table contentArea = new Table();
    protected final Table bottomBar = new Table();
    protected final Label titleLabel;
    protected final ImageButton collapseBtn;
    protected final ImageButton closeBtn;
    protected final Element resizeGrip;
    private final Image line = new Image(Tex.whiteui);
    private final Color accent;

    protected boolean collapsed = false;
    protected boolean focused = false;
    protected boolean stateRestored = false;
    protected float uncollapsedHeight;
    protected WindowManager manager;
    private long lastTitleClickTime = 0;

    public FloatingWindow(WindowSpec spec, WindowManager manager) {
        this.spec = spec;
        this.manager = manager;
        this.uncollapsedHeight = Scl.scl(spec.defaultHeight());

        // Base table settings
        this.accent = Skin.color(spec.accent().color());
        touchable = Touchable.enabled;
        background(Skin.window());

        // The same header as the plugin's menus: a band, the title in white, a line in the window's colour.
        titleBar.background(Skin.header());
        titleBar.margin(4f, 10f, 4f, 4f);

        if (spec.icon() != null) {
            titleBar.image(spec.icon()).size(20f).color(accent).padRight(8f);
        }

        titleLabel = titleBar.add(spec.title()).color(Color.white).growX().left().get();

        if (spec.collapsible()) {
            collapseBtn = new ImageButton(Icon.upOpen, Skin.GLYPH);
            collapseBtn.clicked(this::toggleCollapse);
            titleBar.add(collapseBtn).size(30f).padRight(Kit.TAB_GAP);
        } else {
            collapseBtn = null;
        }

        closeBtn = new ImageButton(Icon.cancel, Skin.GLYPH);
        closeBtn.clicked(this::hide);
        titleBar.add(closeBtn).size(30f);

        // 2. Content area setup with clean padding
        contentArea.margin(10f, 10f, 4f, 10f);
        contentArea.top().left();

        // 3. Bottom bar & Resize grip
        resizeGrip = new Element() {
            @Override
            public void draw() {
                if (!spec.resizable() || collapsed) return;
                float parentAlpha = Draw.getColor().a;
                Draw.color(accent.r, accent.g, accent.b, 0.6f * parentAlpha);
                Lines.stroke(Scl.scl(1.5f));
                float right = x + width;
                float bottom = y;
                Lines.line(right - Scl.scl(10f), bottom, right, bottom + Scl.scl(10f));
                Lines.line(right - Scl.scl(6f), bottom, right, bottom + Scl.scl(6f));
                Draw.color();
            }
        };
        resizeGrip.setSize(Scl.scl(12f), Scl.scl(12f));

        bottomBar.right().bottom();
        bottomBar.margin(0f, 4f, 2f, 4f);
        bottomBar.add(resizeGrip).size(12f);

        // 4. Assemble layout
        rows();
        setFocused(false);

        setSize(Scl.scl(spec.defaultWidth()), uncollapsedHeight);

        // Auto-restore state when parent layout is ready
        update(() -> {
            if (!stateRestored && parent != null && parent.getWidth() > 0) {
                ensureRestored();
            }
        });

        // 5. Input Listeners
        initInput();
    }

    private void initInput() {
        // Window click brings it to front without blocking children
        addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button) {
                if (manager != null) manager.bringToFront(FloatingWindow.this);
                return false;
            }
        });

        // Title bar dragging & double-click collapse
        titleBar.addListener(new InputListener() {
            private float lastStageX, lastStageY;

            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button) {
                if (manager != null) manager.bringToFront(FloatingWindow.this);

                long now = Time.millis();
                if (now - lastTitleClickTime < 300) {
                    toggleCollapse();
                    lastTitleClickTime = 0;
                    return true;
                }
                lastTitleClickTime = now;

                lastStageX = event.stageX;
                lastStageY = event.stageY;
                return true;
            }

            @Override
            public void touchDragged(InputEvent event, float x, float y, int pointer) {
                float dx = event.stageX - lastStageX;
                float dy = event.stageY - lastStageY;
                moveBy(dx, dy);
                lastStageX = event.stageX;
                lastStageY = event.stageY;
                clampToBounds();
            }

            @Override
            public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button) {
                clampToBounds();
                saveState();
            }
        });

        // Corner resizing
        if (spec.resizable()) {
            resizeGrip.addListener(new InputListener() {
                private float lastStageX, lastStageY;

                @Override
                public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button) {
                    if (collapsed) return false;
                    lastStageX = event.stageX;
                    lastStageY = event.stageY;
                    return true;
                }

                @Override
                public void touchDragged(InputEvent event, float x, float y, int pointer) {
                    float dx = event.stageX - lastStageX;
                    float dy = event.stageY - lastStageY;
                    lastStageX = event.stageX;
                    lastStageY = event.stageY;

                    float newW = Math.max(Scl.scl(spec.minWidth()), width + dx);
                    float newH = Math.max(Scl.scl(spec.minHeight()), height - dy);

                    float actualDy = height - newH;
                    y += actualDy;
                    setSize(newW, newH);
                    uncollapsedHeight = newH;
                    invalidateHierarchy();
                    clampToBounds();
                }

                @Override
                public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button) {
                    clampToBounds();
                    saveState();
                }
            });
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

    public Table getContent() {
        return contentArea;
    }

    public FloatingWindow content(Cons<Table> builder) {
        contentArea.clear();
        builder.get(contentArea);
        return this;
    }

    public void setFocused(boolean focused) {
        this.focused = focused;
        // The window in front keeps its full colour; the others fade to the colour's dark band.
        line.setColor(focused ? accent : Skin.color(spec.accent().band()));
    }

    /** A collapsed window has only its header, so the pane's frame wraps the header and nothing else. */
    private void rows() {
        clearChildren();
        add(titleBar).growX().height(38f).row();
        add(line).growX().height(Kit.LINE).row();
        if (collapsed) return;
        add(contentArea).grow().row();
        add(bottomBar).growX().height(8f);
    }

    public boolean isCollapsed() {
        return collapsed;
    }

    public void toggleCollapse() {
        if (!spec.collapsible()) return;

        float topY = y + height;
        collapsed = !collapsed;
        rows();

        if (collapsed) {
            uncollapsedHeight = height;
            float titleHeight = getPrefHeight();
            y = topY - titleHeight;
            setHeight(titleHeight);
            if (collapseBtn != null) collapseBtn.getStyle().imageUp = Icon.downOpen;
        } else {
            y = topY - uncollapsedHeight;
            setHeight(uncollapsedHeight);
            if (collapseBtn != null) collapseBtn.getStyle().imageUp = Icon.upOpen;
        }

        invalidateHierarchy();
        clampToBounds();
        saveState();
    }

    public void clampToBounds() {
        if (parent == null || parent.getWidth() <= 0) return;
        float margin = Scl.scl(6f);

        // Auto-adapt window size to fit within smaller parent screens (Mobile responsiveness)
        float maxW = Math.max(Scl.scl(spec.minWidth()), parent.getWidth() - margin * 2f);
        float maxH = Math.max(Scl.scl(spec.minHeight()), parent.getHeight() - margin * 2f);

        if (width > maxW || (!collapsed && height > maxH)) {
            float newW = Math.min(width, maxW);
            float newH = collapsed ? height : Math.min(height, maxH);
            setSize(newW, newH);
            if (!collapsed) uncollapsedHeight = newH;
            invalidateHierarchy();
        }

        float maxX = Math.max(margin, parent.getWidth() - width - margin);
        float maxY = Math.max(margin, parent.getHeight() - height - margin);
        setPosition(
            Mathf.clamp(x, margin, maxX),
            Mathf.clamp(y, margin, maxY)
        );
    }

    /** Restores the saved state once. A second restore would give a collapsed window its full height. */
    public void ensureRestored() {
        if (stateRestored || parent == null || parent.getWidth() <= 0 || parent.getHeight() <= 0) return;
        stateRestored = true;
        restoreState();
    }

    private void restoreState() {
        // Read everything first: toggleCollapse saves the current state, which would overwrite the saved "open".
        boolean wasCollapsed = Core.settings.getBool("lucid_win_" + spec.id() + "_collapsed", false);
        boolean wasOpen = Core.settings.getBool("lucid_win_" + spec.id() + "_open", false);
        float savedW = Core.settings.getFloat("lucid_win_" + spec.id() + "_w", spec.defaultWidth());
        float savedH = Core.settings.getFloat("lucid_win_" + spec.id() + "_h", spec.defaultHeight());

        float w = Math.max(Scl.scl(spec.minWidth()), Math.min(Scl.scl(savedW), parent.getWidth()));
        float h = Math.max(Scl.scl(spec.minHeight()), Math.min(Scl.scl(savedH), parent.getHeight()));

        setSize(w, h);
        uncollapsedHeight = h;

        float defaultX = (parent.getWidth() - w) / 2f;
        float defaultY = (parent.getHeight() - h) / 2f;

        float normX = Core.settings.getFloat("lucid_win_" + spec.id() + "_x", defaultX / parent.getWidth());
        float normY = Core.settings.getFloat("lucid_win_" + spec.id() + "_y", defaultY / parent.getHeight());

        setPosition(normX * parent.getWidth(), normY * parent.getHeight());
        if (wasOpen) visible = true;
        clampToBounds();

        if (wasCollapsed && !collapsed) {
            toggleCollapse();
        }

        if (wasOpen && manager != null) manager.bringToFront(this);
    }

    public void saveState() {
        if (parent == null || parent.getWidth() <= 0 || parent.getHeight() <= 0) return;

        float fullY = collapsed ? (y + height - uncollapsedHeight) : y;

        Core.settings.put("lucid_win_" + spec.id() + "_x", x / parent.getWidth());
        Core.settings.put("lucid_win_" + spec.id() + "_y", fullY / parent.getHeight());
        Core.settings.put("lucid_win_" + spec.id() + "_w", width / Scl.scl(1f));
        Core.settings.put("lucid_win_" + spec.id() + "_h", uncollapsedHeight / Scl.scl(1f));
        Core.settings.put("lucid_win_" + spec.id() + "_collapsed", collapsed);
        Core.settings.put("lucid_win_" + spec.id() + "_open", visible);
        Core.settings.saveValues();
    }

    public void hide() {
        visible = false;
        if (Core.scene != null) {
            Element focus = Core.scene.getScrollFocus();
            if (focus != null && focus.isDescendantOf(this)) {
                Core.scene.setScrollFocus(null);
            }
            Element kb = Core.scene.getKeyboardFocus();
            if (kb != null && kb.isDescendantOf(this)) {
                Core.scene.setKeyboardFocus(null);
            }
        }
        saveState();
    }

    public void show() {
        ensureRestored();
        visible = true;
        if (manager != null) manager.bringToFront(this);
        clampToBounds();
        saveState();
    }

    public void toggle() {
        if (visible) hide();
        else show();
    }

}
