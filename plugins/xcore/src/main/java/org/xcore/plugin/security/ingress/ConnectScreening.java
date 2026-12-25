package org.xcore.plugin.security.ingress;

import arc.func.Cons2;
import arc.net.FrameworkMessage;
import arc.struct.ObjectMap;
import arc.util.Reflect;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.Vars;
import mindustry.net.ArcNetProvider.ArcConnection;
import mindustry.net.Net;
import mindustry.net.NetConnection;
import mindustry.net.Packets.ConnectPacket;
import mindustry.net.Packets.KickReason;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.GameThread;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.metrics.MetricsService;
import org.xcore.plugin.metrics.Tags;
import org.xcore.plugin.metrics.XcoreMetrics;
import org.xcore.plugin.startup.ShutdownOrder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Runs the slow join checks before Mindustry handles a {@link ConnectPacket}, so the game goes on
 * while a player's ban is looked up.
 *
 * <p>The packet is held back until the verdict is in and then given to Mindustry's own handler, which
 * runs whole, with all of its checks, on the game thread. The gate stays where it was: that handler
 * fires {@code ConnectPacketEvent}, whose listener asks {@link #verdict}. A held verdict counts there
 * once, for the very packet it was made for. Anything else, such as a plugin that replaced the packet
 * handler, gets every check on the spot, on the game thread, so no way past this class is a way past
 * the checks.
 *
 * <p>Until then the connection has no player, and Mindustry drops whatever else it sends.
 *
 * <p>All state belongs to the game thread.
 */
@Singleton
@RequiredArgsConstructor
public class ConnectScreening {

    /** Connections checked at once. The others wait their turn. */
    static final int MAX_RUNNING = 16;
    /** Connections held back at once, checked or waiting. The ones above are refused. */
    static final int MAX_PENDING = 256;

    private final IngressService ingress;
    private final Async async;
    private final TomlXcoreConfig config;
    private final MetricsService metrics;

    /** In order of arrival. */
    private final Map<NetConnection, Pending> pending = new LinkedHashMap<>();
    private int running;
    private boolean full;
    private boolean stopped;
    private @Nullable Admission admission;

    private Cons2<NetConnection, Object> next;
    private Cons2<NetConnection, Object> installed;

    /** Takes the place of the current handler of {@link ConnectPacket} and passes the packets on to it. */
    public void install() {
        try {
            next = handlers().get(ConnectPacket.class);
        } catch (RuntimeException e) {
            PLog.errTag("Ingress", "Mindustry's packet handlers were not found", e);
        }
        if (next == null) {
            PLog.warnTag("Ingress", "Cannot hold connections back: the game waits while each one is checked");
            return;
        }
        installed = (con, packet) -> onConnectPacket(con, (ConnectPacket) packet);
        handlers().put(ConnectPacket.class, installed);
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public void stop() {
        if (GameThread.isGameThread()) uninstall();
        else async.main(this::uninstall);
    }

    private void uninstall() {
        stopped = true;
        // A handler that wraps this one stays; its packets are passed on unscreened from now on.
        if (installed != null && handlers().get(ConnectPacket.class) == installed) {
            handlers().put(ConnectPacket.class, next);
        }
        pending.keySet().forEach(NetConnection::close);
        pending.clear();
    }

    private static ObjectMap<Class<?>, Cons2<NetConnection, Object>> handlers() {
        return Reflect.get(Net.class, Vars.net, "serverListeners");
    }

    private void onConnectPacket(NetConnection con, ConnectPacket packet) {
        if (stopped) {
            next.get(con, packet);
            return;
        }
        if (con.kicked) return;
        if (con.hasBegunConnecting || pending.remove(con) != null) {
            // A client connects once. Mindustry says the same to a second attempt.
            con.kick(KickReason.idInUse);
            return;
        }

        AccessResult fast = ingress.runFastChecks(con, packet);
        if (fast instanceof AccessResult.Denied) {
            admit(new Pending(con, packet), fast);
            return;
        }

        forgetClosed();
        if (pending.size() >= MAX_PENDING) {
            if (!full) PLog.warnTag("Ingress", "@ connections are being checked; refusing new ones", MAX_PENDING);
            full = true;
            refuseUnchecked(con);
            return;
        }
        pending.put(con, new Pending(con, packet));
        startWaiting();
    }

    private void startWaiting() {
        long budget = TimeUnit.MILLISECONDS.toNanos(config.server.ingressHandshakeBudgetMillis);
        for (Pending connect : new ArrayList<>(pending.values())) {
            if (running >= MAX_RUNNING) return;
            if (connect.started) continue;
            if (System.nanoTime() - connect.arrived < budget) {
                start(connect);
            } else {
                pending.remove(connect.con);
                refuseUnchecked(connect.con);
            }
        }
    }

    private void start(Pending connect) {
        Supplier<AccessResult> checks = ingress.prepareSlowChecks(connect.con, connect.packet);
        Thread.ofVirtual().name("ingress").start(() -> {
            AccessResult verdict = null;
            try {
                verdict = checks.get();
            } catch (Throwable e) {
                PLog.errTag("Ingress", "Could not check a connection", e);
            }
            AccessResult result = verdict;
            async.main(() -> finish(connect, result));
        });
        connect.started = true;
        running++;
    }

    private void finish(Pending connect, @Nullable AccessResult verdict) {
        running--;
        // Not the same entry: refused meanwhile, or the server is stopping.
        boolean held = pending.remove(connect.con, connect);
        forgetClosed();
        startWaiting();
        full = full && pending.size() >= MAX_PENDING;
        if (!held || !connect.con.isConnected()) return;
        if (verdict == null) refuseUnchecked(connect.con);
        else admit(connect, verdict);
    }

    /** Hands the packet to Mindustry, whose handler asks {@link #verdict} before it does anything else. */
    private void admit(Pending connect, AccessResult verdict) {
        NetConnection con = connect.con;
        admission = new Admission(connect, verdict);
        try {
            next.get(con, connect.packet);
        } finally {
            admission = null;
        }

        if (con.player == null) {
            // Mindustry leaves an address that was banned meanwhile connected and without an answer.
            if (!con.kicked && con.isConnected() && isAddressBanned(con)) con.kick(KickReason.banned);
        } else if (con instanceof ArcConnection) {
            // The world is queued without waking the network thread, which may sleep for another
            // 250 ms on an empty server. Any packet wakes it, and clients ignore this one.
            con.send(FrameworkMessage.keepAlive, true);
        }
    }

    private static boolean isAddressBanned(NetConnection con) {
        return Vars.netServer.admins.isIPBanned(con.address) || Vars.netServer.admins.isSubnetBanned(con.address);
    }

    /** The answer of the join checks to a packet that Mindustry is about to accept. */
    public AccessResult verdict(NetConnection con, ConnectPacket packet) {
        Admission current = admission;
        admission = null;
        if (current == null || !current.connect.isFor(con, packet)) return ingress.validate(con, packet);
        if (current.verdict instanceof AccessResult.Denied) return current.verdict;
        return ingress.repeatFastChecks(con, packet);
    }

    /**
     * A ban was stored just now. The checks of a held connection may have read the bans before that,
     * and it has no player yet that could be kicked.
     */
    public void refuseBanned(@Nullable String uuid, @Nullable String ip) {
        for (Pending connect : new ArrayList<>(pending.values())) {
            if (uuid != null && uuid.equals(connect.uuid) || ip != null && ip.equals(connect.con.address)) {
                pending.remove(connect.con);
                connect.con.kick(KickReason.banned);
            }
        }
    }

    /**
     * Refuses a connection the checks never got to, whatever {@code ingress_failure_mode} says: a
     * crowd of connections must not become a way in.
     */
    private void refuseUnchecked(NetConnection con) {
        metrics.increment(XcoreMetrics.INGRESS_DENIALS_TOTAL, Tags.of("check", "ConnectScreening", "silent", "true"));
        con.close();
    }

    private void forgetClosed() {
        pending.keySet().removeIf(con -> !con.isConnected());
    }

    private record Admission(Pending connect, AccessResult verdict) {
    }

    private static final class Pending {
        private final NetConnection con;
        private final ConnectPacket packet;
        private final String uuid;
        private final String usid;
        private final String name;
        private final long arrived = System.nanoTime();
        private boolean started;

        private Pending(NetConnection con, ConnectPacket packet) {
            this.con = con;
            this.packet = packet;
            uuid = packet.uuid;
            usid = packet.usid;
            name = packet.name;
        }

        /** Whether this is the connection and the packet that were checked, and still says the same. */
        private boolean isFor(NetConnection con, ConnectPacket packet) {
            return this.con == con && this.packet == packet && Objects.equals(uuid, packet.uuid)
                    && Objects.equals(usid, packet.usid) && Objects.equals(name, packet.name);
        }
    }
}
