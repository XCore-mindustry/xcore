package admintools.history;

import admintools.client.ui.LocalGateway;
import admintools.client.ui.PanelSize;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;

/** Hosts the history session inside a floating window. Updates are applied only while the panel is visible. */
public final class HistoryWindow {
    private final Table content;
    private final Table host = new Table();
    private final HistoryTransport transport;
    private final LocalGateway<HistoryModel, HistoryController.Event> gateway;
    private PanelSize size = new PanelSize(1f, 1f), rendered;
    private boolean dirty;

    public HistoryWindow(Table content, Runnable hide, HistoryTransport transport) {
        this.content = content;
        this.transport = transport;
        host.top().left();
        content.add(host).grow();
        var controller = new HistoryController(() -> size, transport::more);
        gateway = new LocalGateway<>(host, controller, HistoryModel.initial(transport.snapshot()), hide);
        gateway.onBuild(ui -> {
            var search = (TextField) ui.find("history.search");
            search.changed(() -> ui.session().dispatch(new HistoryController.Search(search.getText())));
        });
        transport.observe(() -> dirty = true);
        // Group.act skips invisible children, so a hidden or collapsed window never renders.
        host.update(this::sync);
    }

    private void sync() {
        float scale = Scl.scl(1f);
        float width = (content.getWidth() - content.getMarginLeft() - content.getMarginRight()) / scale;
        float height = (content.getHeight() - content.getMarginTop() - content.getMarginBottom()) / scale;
        if (width <= 0f || height <= 0f) return;
        size = new PanelSize(width, height);
        if (rendered == null || Math.abs(rendered.width() - width) >= 1f
                || rendered.shortPanel() != size.shortPanel()) {
            rendered = size;
            gateway.resize();
        }
        if (dirty) {
            dirty = false;
            gateway.session().dispatch(new HistoryController.Refresh(transport.snapshot()));
        }
    }
}
