package admintools.portal;

import admintools.client.Servers;
import arc.Core;
import mindustry.Vars;

public final class PortalNetwork {
    private PortalNetwork() {}

    public static PortalDiscovery discovery() {
        return new PortalDiscovery((address, found, failed) -> Vars.net.pingHost(address.host(), address.port(),
                host -> found.accept(new PortalDiscovery.Server(address.port(), PortalDiscovery.name(host.name),
                        host.players, host.ping)),
                error -> failed.run()), Servers::portal);
    }

    public static void connect(Servers.Address address) {
        if (address == null) return;
        if (Vars.net.client() || Vars.net.active()) Vars.netClient.disconnectQuietly();
        Vars.player.name(Core.settings.getString("name"));
        Vars.ui.join.connect(address.host(), address.port());
    }
}
