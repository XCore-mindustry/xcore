package admintools.auth;

import admintools.client.ClientSession;
import admintools.client.ui.LocalModal;
import admintools.ui.components.ToastManager;
import arc.Core;
import arc.scene.ui.CheckBox;
import arc.scene.ui.layout.Table;

public final class AuthWindow implements ClientSession.Part {
    private final AuthManager auth;
    private LocalModal<AuthSnapshot, AuthController.Event> active;

    public AuthWindow(AuthManager auth) {
        this.auth = auth;
    }

    public AuthSnapshot.Mode mode() {
        return auth.mode();
    }

    public void show() {
        if (active != null) return;
        var password = new PasswordInput();
        var controller = new AuthController(auth, password::take, command -> {
            Core.app.setClipboardText(command);
            ToastManager.info(Core.bundle.get("admintools.auth.copied"));
        }, LocalModal::screen);
        active = new LocalModal<>(controller, auth.snapshot(), AuthController.Action.CLOSE, () -> {
            auth.observe(null);
            password.clear();
            active = null;
        });
        var gateway = active.gateway();
        gateway.onBuild(ui -> {
            password.attach((Table) ui.find("auth.input"), ui.session().model().passwordSet());
            if (ui.find("auth.remember") instanceof CheckBox remember && ui.find("auth.auto") instanceof CheckBox auto) {
                wrap(remember);
                wrap(auto);
                remember.changed(() -> {
                    if (!remember.isChecked()) auto.setChecked(false);
                    else if (auth.autoLogin()) auto.setChecked(true);
                });
                auto.changed(() -> {
                    if (auto.isChecked()) remember.setChecked(true);
                });
            }
        });
        auth.observe(snapshot -> gateway.session().dispatch(new AuthController.Changed(snapshot)));
        active.show();
        auth.requestStatus();
    }

    private static void wrap(CheckBox box) {
        box.getLabel().setWrap(true);
        box.getLabelCell().growX().minWidth(0);
    }

    @Override
    public void reset(boolean server) {
        if (active != null) active.gateway().detach();
    }
}
