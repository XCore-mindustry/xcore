package admintools.ui.window;

import admintools.input.FreeCamController;
import admintools.auth.AuthSnapshot.Mode;
import admintools.auth.AuthWindow;
import admintools.client.ui.Skin;
import arc.Core;
import arc.input.KeyCode;
import arc.math.Mathf;
import arc.scene.event.InputEvent;
import arc.scene.event.InputListener;
import arc.scene.event.Touchable;
import arc.scene.ui.ImageButton;
import arc.scene.ui.ImageButton.ImageButtonStyle;
import arc.scene.ui.Label;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;
import arc.struct.ObjectMap;
import mindustry.gen.Icon;
import arc.graphics.Color;
import mindustry.graphics.Pal;
import mindustry.ui.Styles;

/**
 * A sleek floating taskbar/dock for quickly toggling AdminTools windows on both Android and Desktop.
 * Truly collapses into a compact 34x34 pill button, and expands to full dock with drag handle.
 */
public class QuickDock extends Table {
    private final WindowManager manager;
    private final Table itemsTable = new Table();
    private final ObjectMap<String, ImageButton> dockButtons = new ObjectMap<>();
    private final ObjectMap<String, Label> badgeLabels = new ObjectMap<>();
    private boolean isCollapsed = false;
    private boolean dockRestored = false;
    private boolean wasDragged = false;

    private final InputListener dragListener = new InputListener() {
        private float lastStageX, lastStageY;

        @Override
        public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button) {
            lastStageX = event.stageX;
            lastStageY = event.stageY;
            wasDragged = false;
            return true;
        }

        @Override
        public void touchDragged(InputEvent event, float x, float y, int pointer) {
            float dx = event.stageX - lastStageX;
            float dy = event.stageY - lastStageY;
            if (Math.abs(dx) > 3f || Math.abs(dy) > 3f) {
                wasDragged = true;
            }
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
    };

    public QuickDock(WindowManager manager, AuthWindow auth) {
        this.manager = manager;

        touchable = Touchable.enabled;
        background(Skin.window());

        // Setup item buttons in container
        itemsTable.left();
        setupAuthButton(auth);
        setupFreeCamButton();

        rebuildLayout();

        // Auto-restore state when parent is laid out
        update(() -> {
            if (!dockRestored && parent != null && parent.getWidth() > 0) {
                ensureRestored();
            }
        });
    }

    public boolean isCollapsed() {
        return isCollapsed;
    }

    public void toggleCollapse() {
        isCollapsed = !isCollapsed;
        rebuildLayout();
        saveState();
    }

    public void rebuildLayout() {
        clear();

        if (isCollapsed) {
            margin(4f, 8f, 4f, 8f);

            ImageButton dragHandle = new ImageButton(Icon.move, new ImageButtonStyle(Styles.clearNonei));
            dragHandle.getStyle().imageUpColor = Color.gray;
            dragHandle.addListener(dragListener);

            ImageButton expandBtn = new ImageButton(Icon.rightOpen, new ImageButtonStyle(Skin.GLYPH));
            expandBtn.getStyle().imageUpColor = Pal.accent;
            expandBtn.clicked(this::toggleCollapse);

            Table slot = new Table();
            slot.stack(expandBtn, new Table(t -> {
                t.top().right();
                Label badge = new Label("");
                badge.setColor(Pal.remove);
                badge.setFontScale(0.7f);
                badge.update(() -> {
                    boolean hasBadge = false;
                    for (Label l : badgeLabels.values()) {
                        if (l.visible) {
                            hasBadge = true;
                            break;
                        }
                    }
                    badge.setText(hasBadge ? "●" : "");
                    badge.visible = hasBadge;
                });
                t.add(badge).padRight(-2f).padTop(-2f);
            })).size(28f);

            add(dragHandle).size(28f).padRight(6f);
            add(slot).size(28f);
        } else {
            margin(4f, 8f, 4f, 8f);

            ImageButton dragHandle = new ImageButton(Icon.move, new ImageButtonStyle(Styles.clearNonei));
            dragHandle.getStyle().imageUpColor = Color.gray;
            dragHandle.addListener(dragListener);

            ImageButton collapseBtn = new ImageButton(Icon.leftOpen, new ImageButtonStyle(Skin.GLYPH));
            collapseBtn.clicked(this::toggleCollapse);

            add(dragHandle).size(28f).padRight(6f);
            add(itemsTable);
            add(collapseBtn).size(28f).padLeft(6f);
        }

        pack();
        invalidateHierarchy();
        clampToBounds();
    }

    private void setupAuthButton(AuthWindow auth) {
        ImageButton button = new ImageButton(Icon.lock, new ImageButtonStyle(Skin.GLYPH));
        button.clicked(auth::show);
        button.update(() -> {
            button.getStyle().imageUp = auth.mode() == Mode.ADMIN ? Icon.admin : Icon.lock;
            button.getStyle().imageUpColor = auth.mode() == Mode.ADMIN ? Pal.accent : Color.lightGray;
        });
        itemsTable.add(button).size(30f).pad(0f, 3f, 0f, 3f).visible(() -> auth.mode() != Mode.OFFLINE);
    }

    private void setupFreeCamButton() {
        ImageButton camBtn = new ImageButton(Icon.eye, new ImageButtonStyle(Skin.GLYPH));
        camBtn.clicked(() -> FreeCamController.get().toggle());

        camBtn.update(() -> camBtn.getStyle().imageUpColor =
                FreeCamController.get().isActive() ? Pal.accent : Color.lightGray);

        var cell = itemsTable.add(camBtn).size(30f).pad(0f, 3f, 0f, 3f);
        cell.visible(() -> FreeCamController.get().isSupported());
    }

    public void registerWindow(WindowSpec spec) {
        ImageButton btn = new ImageButton(spec.icon() != null ? spec.icon() : Icon.admin, new ImageButtonStyle(Skin.GLYPH));
        Color accent = Skin.color(spec.accent().color());
        btn.update(() -> {
            var window = manager.getWindow(spec.id());
            btn.getStyle().imageUpColor = window != null && window.visible ? accent : Color.lightGray;
        });
        btn.clicked(() -> manager.toggle(spec.id()));

        Table slot = new Table();
        slot.stack(btn, new Table(t -> {
            t.top().right();
            Label badge = new Label("");
            badge.setColor(Pal.remove);
            badge.setFontScale(0.75f);
            badge.visible = false;
            t.add(badge).padRight(-2f).padTop(-2f);
            badgeLabels.put(spec.id(), badge);
        })).size(30f);

        dockButtons.put(spec.id(), btn);
        itemsTable.add(slot).size(30f).pad(0f, 3f, 0f, 3f);
        pack();
        clampToBounds();
    }

    public void setBadge(String windowId, String text, boolean isVisible) {
        Label label = badgeLabels.get(windowId);
        if (label != null) {
            label.setText(text);
            label.visible = isVisible;
        }
    }

    public void ensureRestored() {
        if (dockRestored || parent == null || parent.getWidth() <= 0) return;
        dockRestored = true;
        pack();

        float defaultX = (parent.getWidth() - getPrefWidth()) / 2f;
        float defaultY = parent.getHeight() - getPrefHeight() - Scl.scl(12f);

        float normX = Core.settings.getFloat("lucid_dock_x", defaultX / parent.getWidth());
        float normY = Core.settings.getFloat("lucid_dock_y", defaultY / parent.getHeight());

        setPosition(normX * parent.getWidth(), normY * parent.getHeight());
        clampToBounds();

        if (Core.settings.getBool("lucid_dock_collapsed", false) && !isCollapsed) {
            isCollapsed = true;
            rebuildLayout();
        }
    }

    public void clampToBounds() {
        if (parent == null || parent.getWidth() <= 0) return;
        float safeMargin = Scl.scl(8f);
        float maxX = Math.max(safeMargin, parent.getWidth() - width - safeMargin);
        float maxY = Math.max(safeMargin, parent.getHeight() - height - safeMargin);
        setPosition(
            Mathf.clamp(x, safeMargin, maxX),
            Mathf.clamp(y, safeMargin, maxY)
        );
    }

    public void saveState() {
        if (parent == null || parent.getWidth() <= 0 || parent.getHeight() <= 0) return;
        Core.settings.put("lucid_dock_x", x / parent.getWidth());
        Core.settings.put("lucid_dock_y", y / parent.getHeight());
        Core.settings.put("lucid_dock_collapsed", isCollapsed);
        Core.settings.saveValues();
    }
}
