package admintools.client;

import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Server identity comes from the connection event. A capability packet alone never unlocks credentials. */
public final class ClientSession {
    public static final String HOST = Servers.FALLBACK_HOST;
    public static final int FIRST_PORT = Servers.FIRST_PORT;

    private final String version;
    private final BooleanSupplier online;
    private final BiConsumer<String, String> network;
    private final Consumer<Runnable> main;
    private long generation;
    private boolean trusted;
    private String host;
    private boolean announced;

    public ClientSession(String version, BooleanSupplier online, BiConsumer<String, String> network, Consumer<Runnable> main) {
        this.version = version;
        this.online = online;
        this.network = network;
        this.main = main;
    }

    public void connect(String host, int port) {
        generation++;
        announced = false;
        this.host = host;
        trusted = Servers.trusted(host, port);
    }

    /** World changes can reset game state on the same server. The next connection replaces the address. */
    public void reset() {
        generation++;
        if (!online.getAsBoolean()) {
            trusted = false;
            announced = false;
        }
    }

    public void begin() {
        if (!online.getAsBoolean()) return;
        announced = true;
        network.accept("adm_mod_end", version);
        hello();
    }

    public void hello() {
        if (online.getAsBoolean()) network.accept("tilelogger_hello", "2");
    }

    public boolean active() {
        return announced && online.getAsBoolean();
    }

    public boolean trusted() {
        return trusted && active();
    }

    /** The address this session connected to, for the plugin's own entry in its server list. */
    public String host() {
        return host;
    }

    public void send(String name, String data) {
        if (active()) network.accept(name, data);
    }

    public void post(Runnable action) {
        if (!active()) return;
        long expected = generation;
        main.accept(() -> {
            if (generation == expected && active()) action.run();
        });
    }
}
