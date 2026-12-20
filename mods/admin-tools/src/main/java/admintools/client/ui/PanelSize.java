package admintools.client.ui;

import org.xcore.ui.Ui;
import org.xcore.ui.VNode;

import java.util.function.Consumer;

/** Already scaled inner dimensions, excluding the window margins and title bar. */
public record PanelSize(float width, float height) {
    public boolean shortPanel() {
        return height < 420f;
    }

    public VNode list(String id, Consumer<Ui.TableBuilder> items) {
        return Ui.pane(pane -> pane.id(id).style("noBarPane")
                .layout(l -> l.width(width).growY()).table(items));
    }
}
