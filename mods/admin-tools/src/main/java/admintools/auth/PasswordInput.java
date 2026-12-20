package admintools.auth;

import arc.Core;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import mindustry.gen.Icon;
import mindustry.ui.Styles;
import org.xcore.ui.kit.Kit;

/** The unregistered native field is never in UiTreeBuilder's form map, even when revealed. */
final class PasswordInput {
    private TextField field;

    void attach(Table host, boolean passwordSet) {
        clear();
        if (host == null) return;
        field = new TextField();
        field.setPasswordCharacter('*');
        field.setPasswordMode(true);
        // Arc's generic Android text dialog is always plaintext. Use the IME on this masked field.
        field.removeInputDialog();
        field.setMessageText(Core.bundle.get(passwordSet
                ? "admintools.auth.pass_placeholder" : "admintools.auth.new_password"));
        host.add(field).minWidth(0).growX().height(Kit.FIELD_HEIGHT);
        host.button(Icon.eye, Styles.clearTogglei, Kit.TILE_ICON, () -> field.setPasswordMode(!field.isPasswordMode()))
                .size(Kit.FIELD_HEIGHT);
    }

    String take() {
        if (field == null) return "";
        String password = field.getText();
        field.clearText();
        field.setPasswordMode(true);
        return password;
    }

    void clear() {
        if (field == null) return;
        field.clearText();
        field.setPasswordMode(true);
        field = null;
        if (Core.app.isMobile()) Core.input.setOnscreenKeyboardVisible(false);
    }
}
