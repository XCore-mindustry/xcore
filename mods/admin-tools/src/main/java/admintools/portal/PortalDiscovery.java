package admintools.portal;

import arc.util.Strings;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Pings every XCore port once per refresh. Answers from an earlier refresh and repeated answers are dropped. */
public final class PortalDiscovery {
    static final int FIRST_PORT = 7000, LAST_PORT = 7025;
    private final Pinger pinger;
    private final TreeMap<Integer, Server> servers = new TreeMap<>();
    private final Set<Integer> waiting = new HashSet<>();
    private Runnable listener = () -> {};
    private long generation;

    public interface Pinger {
        void ping(int port, Consumer<Server> found, Runnable failed);
    }

    public record Server(int port, String name, int players, int ping) {}

    public record Snapshot(long generation, List<Server> servers, boolean searching) {}

    public PortalDiscovery(Pinger pinger) {
        this.pinger = pinger;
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
        for (int port = FIRST_PORT; port <= LAST_PORT; port++) waiting.add(port);
        listener.run();
        for (int port = FIRST_PORT; port <= LAST_PORT; port++) {
            int target = port;
            pinger.ping(port, server -> answer(attempt, target, server), () -> answer(attempt, target, null));
        }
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
