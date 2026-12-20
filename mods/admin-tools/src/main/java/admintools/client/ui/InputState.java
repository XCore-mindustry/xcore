package admintools.client.ui;

import arc.scene.Element;
import arc.scene.ui.CheckBox;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;

import java.util.HashMap;
import java.util.Map;

/** Short-lived state across a root rebuild. Only fields registered by UiTreeBuilder participate. */
final class InputState {
    private final Map<String, String> drafts = new HashMap<>();
    private final Map<String, Boolean> checks = new HashMap<>();
    private String focus;
    private int cursor;
    private float scroll;
    private boolean scrollFocused;

    static InputState capture(Table host, Map<String, Element> elements, boolean keepDraft) {
        var state = new InputState();
        elements.forEach((id, element) -> {
            if (element instanceof TextField field && !field.isPasswordMode()) {
                if (keepDraft) state.drafts.put(id, field.getText());
                if (field.getScene() != null && field.hasKeyboard()) {
                    state.focus = id;
                    state.cursor = field.getCursorPosition();
                }
            } else if (keepDraft && element instanceof CheckBox box) {
                state.checks.put(id, box.isChecked());
            }
        });
        // Kit.body creates a single unnamed scroll pane.
        ScrollPane pane = host.find(e -> e instanceof ScrollPane);
        if (pane != null) {
            state.scroll = pane.getScrollY();
            state.scrollFocused = pane.getScene() != null && pane.getScene().getScrollFocus() == pane;
        }
        return state;
    }

    void restore(Table host, Map<String, Element> elements) {
        elements.forEach((id, element) -> {
            if (element instanceof TextField field && !field.isPasswordMode()) {
                if (drafts.containsKey(id)) field.setText(drafts.get(id));
                if (id.equals(focus) && field.getScene() != null) {
                    field.setCursorPosition(Math.min(cursor, field.getText().length()));
                    field.getScene().setKeyboardFocus(field);
                }
            } else if (element instanceof CheckBox box && checks.containsKey(id)) {
                box.setChecked(checks.get(id));
            }
        });
        ScrollPane pane = host.find(e -> e instanceof ScrollPane);
        if (pane != null && host.getScene() != null) {
            if (scrollFocused) host.getScene().setScrollFocus(pane);
            if (scroll > 0) {
                host.validate();
                pane.validate();
                pane.setScrollY(scroll);
                pane.updateVisualScroll();
            }
        }
    }
}
