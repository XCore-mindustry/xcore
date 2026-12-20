package admintools.history;

import admintools.client.ui.PanelHost;
import admintools.rollback.RollbackWindow;
import admintools.ui.components.ToastManager;
import arc.Core;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;

public final class HistoryWindow {
    private HistoryWindow() {}

    public static void install(Table content, Runnable hide, HistoryTransport transport, RollbackWindow rollback) {
        var panel = new PanelHost<>(content, hide, size -> new HistoryController(size, transport::more, pid -> {
                    Core.app.setClipboardText(String.valueOf(pid));
                    ToastManager.info(Core.bundle.format("admintools.history.copied", pid));
                }, rollback::available, pid -> {
                    hide.run();
                    rollback.open(pid);
                }),
                HistoryModel.initial(transport.snapshot()));
        panel.gateway().onBuild(ui -> {
            var search = (TextField) ui.find("history.search");
            search.changed(() -> ui.session().dispatch(new HistoryController.Search(search.getText())));
        });
        Runnable refresh = () -> panel.post(() -> new HistoryController.Refresh(transport.snapshot()));
        transport.observe(refresh);
        rollback.observe(refresh);
    }
}
