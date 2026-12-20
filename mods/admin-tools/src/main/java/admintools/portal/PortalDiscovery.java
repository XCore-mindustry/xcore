package admintools.portal;

import admintools.client.Servers.Address;
import arc.util.Strings;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Pings every XCore address once per refresh. Answers from an earlier refresh and repeated answers are dropped. */
public final class PortalDiscovery {
    private final Pinger pinger;
    private final Supplier<List<Address>> addresses;
    private final TreeMap<Integer, Server> servers = new TreeMap<>();
    private final Map<Integer, Address> asked = new HashMap<>();
    private final Set<Integer> waiting = new HashSet<>();
    private Runnable listener = () -> {};
    private long generation;

    public interface Pinger {
        void ping(Address address, Consumer<Server> found, Runnable failed);
    }

    public record Server(int port, String name, int players, int ping) {}

    public record Snapshot(long generation, List<Server> servers, boolean searching) {}

    public PortalDiscovery(Pinger pinger, Supplier<List<Address>> addresses) {
        this.pinger = pinger;
        this.addresses = addresses;
    }

    public void observe(Runnable listener) {
        this.listener = listener;
    }

    public boolean started() {
        return generation != 0;
    }

    public Snapshot snapshot() {
        return new Snapshot(generation, List.copyOf(servers.values()), generation == 0 || !waiting.isEmpty());
    }

    public void refresh() {
        long attempt = ++generation;
        servers.clear();
        waiting.clear();
        asked.clear();
        // Rows are keyed by port: XCore runs every mode on its own port.
        for (var address : addresses.get()) asked.putIfAbsent(address.port(), address);
        waiting.addAll(asked.keySet());
        listener.run();
        for (var address : List.copyOf(asked.values())) {
            int target = address.port();
            pinger.ping(address, server -> answer(attempt, target, server), () -> answer(attempt, target, null));
        }
    }

    /** The address a listed port was pinged at in the current refresh. */
    public Address address(int port) {
        return asked.get(port);
    }

    private void answer(long attempt, int port, Server server) {
        if (attempt != generation || !waiting.remove(port)) return;
        if (server != null) servers.put(port, server);
        listener.run();
    }

    /** Server names carry the network prefix, colors and private-use icons; the window shows only the mode. */
    static String name(String raw) {
        if (raw == null) return "";
        return Strings.stripColors(raw)
                .replaceAll("(?i)x?core", "")
                .replaceAll("[-]", "")
                .replaceAll("^[\\s>›»—–\\-:xX]+", "")
                .trim();
    }
}
