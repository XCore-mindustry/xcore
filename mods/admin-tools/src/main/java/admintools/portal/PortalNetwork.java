package admintools.portal;

import arc.Core;
import mindustry.Vars;

public final class PortalNetwork {
    static final String IP = "159.195.205.212";

    private PortalNetwork() {}

    public static PortalDiscovery discovery() {
        return new PortalDiscovery((port, found, failed) -> Vars.net.pingHost(IP, port,
                host -> found.accept(new PortalDiscovery.Server(port, PortalDiscovery.name(host.name),
                        host.players, host.ping)),
                error -> failed.run()));
    }

    public static void connect(int port) {
        if (Vars.net.client() || Vars.net.active()) Vars.netClient.disconnectQuietly();
        Vars.player.name(Core.settings.getString("name"));
        Vars.ui.join.connect(IP, port);
    }
}
