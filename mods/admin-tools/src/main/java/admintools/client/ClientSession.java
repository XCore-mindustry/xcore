package admintools.client;

import org.xcore.protocol.packet.mod.ModFeatures;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * The one owner of the connection's lifetime. Each server connection and each world on it is a scope.
 * When a scope ends, every registered part resets in registration order and every {@link Deadline} is cancelled,
 * so no timer, request or draft from an earlier world outlives it.
 *
 * <p>Server identity comes from the connection event. A capability packet alone never unlocks credentials.
 *
 * <p>Right after the handshake both sides say what they support ({@link ModFeatures}), so either side can add a field
 * or a packet without a new packet name: the other side uses it only once it was announced.
 */
public final class ClientSession {
    public static final String HOST = Servers.FALLBACK_HOST;
    public static final int FIRST_PORT = Servers.FIRST_PORT;

    /** Anything that keeps state for one connection or one world. */
    public interface Part {
        /**
         * The world ended, or with {@code server} the connection did. Drop requests, replies and drafts.
         * Deadlines are already cancelled.
         */
        void reset(boolean server);

        /** A world finished loading on the current connection. */
        default void loaded() {}
    }

    private final String version;
    private final BooleanSupplier online;
    private final BiConsumer<String, String> network;
    private final Consumer<Runnable> main;
    private final LongSupplier now;
    private final List<Part> parts = new ArrayList<>();
    private final List<Deadline> deadlines = new ArrayList<>();
    private long generation;
    private boolean trusted;
    private String host;
    private boolean announced;
    /** What the admin plugin announced; null until it does, and for releases that never do. */
    private Set<String> features;

    /**
     * @param online whether the client is on a server. It is read on every call, never cached: when a server drops
     *               the client, Mindustry resets the world while still connected and disconnects only afterwards.
     */
    public ClientSession(String version, BooleanSupplier online, BiConsumer<String, String> network,
                         Consumer<Runnable> main, LongSupplier now) {
        this.version = version;
        this.online = online;
        this.network = network;
        this.main = main;
        this.now = now;
    }

    public void register(Part... added) {
        parts.addAll(List.of(added));
    }

    /** A new server connection. Nothing from the previous server carries over. */
    public void connect(String host, int port) {
        end();
        announced = false;
        features = null;
        this.host = host;
        trusted = Servers.trusted(host, port);
        for (Part part : List.copyOf(parts)) part.reset(true);
    }

    /** The world ended: a map change on the same server, or leaving it. The next connection replaces the address. */
    public void reset() {
        end();
        for (Part part : List.copyOf(parts)) part.reset(false);
    }

    public void loaded() {
        hello();
        for (Part part : List.copyOf(parts)) part.loaded();
    }

    private void end() {
        generation++;
        for (Deadline deadline : deadlines) deadline.cancel();
        deadlines.clear();
    }

    public void begin() {
        if (!online()) return;
        announced = true;
        network.accept("adm_mod_end", version);
        network.accept(ModFeatures.CLIENT, ModFeatures.encode(List.of(ModFeatures.TOLERANT_READERS)));
        hello();
    }

    public void hello() {
        if (online()) network.accept("tilelogger_hello", "2");
    }

    public long now() {
        return now.getAsLong();
    }

    /** Runs {@code action} after {@code millis}, unless the scope ends first. */
    public Deadline after(long millis, Runnable action) {
        var deadline = new Deadline(now() + millis, now, action);
        deadlines.add(deadline);
        return deadline;
    }

    /** Runs the deadlines whose time has come. An action may schedule another one, which waits for a later tick. */
    public void tick() {
        if (deadlines.isEmpty()) return;
        long expected = generation;
        for (Deadline deadline : List.copyOf(deadlines)) {
            if (generation != expected) return;
            deadline.over();
        }
        deadlines.removeIf(deadline -> !deadline.pending());
    }

    /** On any server, with or without the admin plugin. TileLogger answers here. */
    public boolean online() {
        return online.getAsBoolean();
    }

    /** On a server whose admin plugin has answered the handshake. */
    public boolean active() {
        return announced && online();
    }

    /** The plugin's answer to the handshake. Only the first one on a connection counts. */
    public void features(String announced) {
        if (active() && features == null) features = ModFeatures.decode(announced);
    }

    /** Whether the admin plugin announced its features at all. Releases before {@link ModFeatures} never do. */
    public boolean announcedFeatures() {
        return active() && features != null;
    }

    public boolean supports(String feature) {
        return announcedFeatures() && features.contains(feature);
    }

    public boolean trusted() {
        return trusted && active();
    }

    /** The address this session connected to, for the plugin's own entry in its server list. */
    public String host() {
        return host;
    }

    /** To the admin plugin. Dropped unless it has answered the handshake. */
    public void send(String name, String data) {
        if (active()) network.accept(name, data);
    }

    /** To whichever plugin listens for {@code name}, such as TileLogger. Dropped only when offline. */
    public void sendAny(String name, String data) {
        if (online()) network.accept(name, data);
    }

    public void post(Runnable action) {
        if (!active()) return;
        long expected = generation;
        main.accept(() -> {
            if (generation == expected && active()) action.run();
        });
    }
}
