package admintools.portal;

import admintools.client.ui.PanelHost;
import arc.scene.ui.layout.Table;

public final class PortalWindow {
    private PortalWindow() {}

    public static void install(Table content, Runnable hide, PortalDiscovery discovery) {
        var panel = new PanelHost<>(content, hide,
                size -> new PortalController(size, discovery::refresh,
                        port -> PortalNetwork.connect(discovery.address(port))), discovery.snapshot());
        discovery.observe(() -> panel.post(() -> new PortalController.Refresh(discovery.snapshot())));
        // The first frame the window is visible starts the first search; later ones come from the button.
        content.update(() -> {
            if (!discovery.started()) discovery.refresh();
        });
    }
}
