package admintools.client.ui;

import org.xcore.ui.Ui;
import org.xcore.ui.VNode;

import java.util.function.Consumer;

/** The window's inner size in UI units, without its margins and title bar. */
public record PanelSize(float width, float height) {
    public boolean shortPanel() {
        return height < 420f;
    }

    public VNode list(String id, Consumer<Ui.TableBuilder> items) {
        // The pane wraps the list in a table of its own height, which would centre a short list. The list fills
        // it and its last, empty row takes the spare height, so the list starts at the top.
        return Ui.pane(pane -> pane.id(id).style("noBarPane").layout(l -> l.width(width).growY()).table(list -> {
            list.layout(l -> l.growX().growY());
            items.accept(list);
            list.row().space(l -> l.growY());
        }));
    }
}
