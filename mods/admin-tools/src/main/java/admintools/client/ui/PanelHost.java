package admintools.client.ui;

import arc.scene.ui.layout.Scl;
import arc.scene.ui.layout.Table;
import org.xcore.ui.runtime.UiController;

import java.util.function.Function;
import java.util.function.Supplier;

/** One xcore-ui session inside a floating window's content. Nothing renders while the window is hidden. */
public final class PanelHost<M, E> {
    private final Table content;
    private final LocalGateway<M, E> gateway;
    private PanelSize size = new PanelSize(1f, 1f), rendered;
    private Supplier<E> pending;

    public PanelHost(Table content, Runnable hide, Function<Supplier<PanelSize>, UiController<M, E>> controller,
                     M initial) {
        this.content = content;
        var host = new Table();
        host.top().left();
        content.add(host).grow();
        gateway = new LocalGateway<>(host, controller.apply(() -> size), initial, hide);
        // Group.act skips invisible children, so a hidden or collapsed window never renders.
        host.update(this::sync);
    }

    public LocalGateway<M, E> gateway() {
        return gateway;
    }

    /** Delivers the event on the next visible frame. A later call replaces one not yet delivered. */
    public void post(Supplier<E> event) {
        pending = event;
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
        if (pending != null) {
            var event = pending;
            pending = null;
            gateway.session().dispatch(event.get());
        }
    }
}
