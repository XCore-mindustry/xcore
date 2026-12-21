package admintools;

import admintools.auth.AuthWindow;
import admintools.client.ClientSession;
import admintools.history.HistoryTransport;
import admintools.history.HistoryWindow;
import admintools.input.FreeCamController;
import admintools.portal.PortalNetwork;
import admintools.portal.PortalWindow;
import admintools.rollback.RollbackWindow;
import admintools.ui.components.ToastManager;
import admintools.ui.window.FloatingWindow;
import admintools.ui.window.WindowManager;
import admintools.ui.window.WindowSpec;
import arc.Core;
import arc.input.KeyCode;
import mindustry.gen.Icon;
import org.xcore.ui.kit.Accent;

public class UIController {
    public final WindowManager windowManager;
    public final FloatingWindow historyWindow;
    public final FloatingWindow portalWindow;
    public final HistoryTransport history;

    public UIController(AuthWindow auth, HistoryTransport history, ClientSession connection) {
        this.history = history;
        windowManager = new WindowManager(auth);
        ToastManager.install();

        var rollback = new RollbackWindow(windowManager, history, connection);
        connection.register(rollback);
        historyWindow = windowManager.createWindow(
                WindowSpec.of("history", Core.bundle.get("admintools.window.history"), Icon.book, Accent.TEAL, 580f, 380f),
                win -> HistoryWindow.install(win.getContent(), win::hide, history, rollback));
        portalWindow = windowManager.createWindow(
                WindowSpec.of("portal", Core.bundle.get("admintools.window.portal"), Icon.host, Accent.BLUE, 480f, 400f),
                win -> PortalWindow.install(win.getContent(), win::hide, PortalNetwork.discovery()));

        windowManager.bindHotkey(KeyCode.h, "history");
        windowManager.bindHotkey(KeyCode.r, "rollback");
        windowManager.bindHotkey(KeyCode.p, "portal");
        windowManager.install(Core.scene);
        FreeCamController.get().installHUD();
    }

    public void setHideAll(boolean hide) {
        windowManager.setHideAll(hide);
    }

    public boolean isHideAll() {
        return windowManager.isHideAll();
    }
}
