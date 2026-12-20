package admintools.client;

import arc.Core;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.net.ServerGroup;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * XCore's game addresses. The plugin sends the live list on every join and the client keeps the last one, so a
 * new IP needs no client release. Before the first join the group from Mindustry's community server list is used,
 * and the old fixed host stays trusted so a client that never got a list still works.
 */
public final class Servers {
    static final String FALLBACK_HOST = "159.195.205.212";
    static final int FIRST_PORT = 7000, LAST_PORT = 7025;
    private static final String SETTING = "admintools-servers";
    private static final String GROUP = "XCore";

    public record Address(String host, int port) {}

    private Servers() {}

    /**
     * The addresses the portal pings, the plugin's list first. The community group fills its gaps: a server that has
     * just restarted has heard no heartbeats yet and lists only itself.
     */
    public static List<Address> portal() {
        var result = new LinkedHashSet<>(parse(Core.settings.getString(SETTING, ""), null));
        result.addAll(community());
        return result.isEmpty() ? fallback() : List.copyOf(result);
    }

    /** A server is XCore when any source lists it. Credentials are only ever sent to such a server. */
    public static boolean trusted(String host, int port) {
        var address = new Address(host, port);
        return fallback().contains(address) || community().contains(address)
                || parse(Core.settings.getString(SETTING, ""), null).contains(address);
    }

    /** Stores the list a trusted server sent; its own entry has no host, so it takes the connection's. */
    public static void remember(String list, String connectedHost) {
        var parsed = parse(list, connectedHost);
        if (parsed.isEmpty()) return;
        var text = new StringBuilder();
        for (var address : parsed) {
            if (text.length() > 0) text.append(',');
            text.append(address.host()).append(':').append(address.port());
        }
        Core.settings.put(SETTING, text.toString());
    }

    /** Reads {@code host:port,host:port}; an empty host means {@code emptyHost}, and bad entries are skipped. */
    static List<Address> parse(String list, String emptyHost) {
        Set<Address> result = new LinkedHashSet<>();
        if (list == null) return List.of();
        for (String entry : list.split(",")) {
            int colon = entry.lastIndexOf(':');
            if (colon < 0) continue;
            String host = entry.substring(0, colon).trim();
            if (host.isEmpty()) host = emptyHost;
            int port;
            try {
                port = Integer.parseInt(entry.substring(colon + 1).trim());
            } catch (NumberFormatException invalid) {
                continue;
            }
            if (host == null || host.isEmpty() || port <= 0 || port > 65535) continue;
            result.add(new Address(host, port));
        }
        return List.copyOf(result);
    }

    private static List<Address> community() {
        Seq<ServerGroup> groups = Vars.defaultServers.isEmpty() ? Vars.cachedServers : Vars.defaultServers;
        var result = new ArrayList<Address>();
        for (var group : groups) {
            if (!GROUP.equals(group.name) || group.addresses == null) continue;
            for (String address : group.addresses) {
                result.addAll(parse(address.contains(":") ? address : address + ":" + Vars.port, null));
            }
        }
        return result;
    }

    private static List<Address> fallback() {
        var result = new ArrayList<Address>();
        for (int port = FIRST_PORT; port <= LAST_PORT; port++) result.add(new Address(FALLBACK_HOST, port));
        return result;
    }
}
