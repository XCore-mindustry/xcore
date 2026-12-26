package org.xcore.plugin.security.ingress;

import arc.func.Cons2;
import arc.net.FrameworkMessage;
import arc.struct.ObjectMap;
import arc.util.Reflect;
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
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.enums.Feature;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Runs the slow join checks before Mindustry handles a {@link ConnectPacket}, so the game goes on
 * while a player's ban is looked up.
 *
 * <p>The packet is held back until the verdict is in and then given to Mindustry's own handler, which
 * runs whole, with all of its checks, on the game thread. The gate stays where it was: that handler
 * fires {@code ConnectPacketEvent}, whose listener asks {@link #verdict}. A held verdict counts there
 * once, for the very packet it was made for. Anything else gets every check on the spot, on the game
 * thread: a plugin that replaced the packet handler, more than {@link #MAX_HELD} connections at once,
 * {@code disable-feature background-join-checks}. So no way past this class is a way past the checks.
 *
 * <p>Until then the connection has no player, and Mindustry drops whatever else it sends.
 *
 * <p>All state belongs to the game thread.
 */
@Singleton
@RequiredArgsConstructor
public class ConnectScreening {

    /** Connections held back, and so checked, at once. The game waits for the checks of the ones above. */
    static final int MAX_HELD = 32;

    private final IngressService ingress;
    private final Async async;
    private final TomlXcoreConfig config;

    private final Map<NetConnection, Held> held = new HashMap<>();
    private @Nullable Admission admission;
    private Cons2<NetConnection, Object> next;

    /** Takes the place of the current handler of {@link ConnectPacket} and passes the packets on to it. */
    public void install() {
        try {
            ObjectMap<Class<?>, Cons2<NetConnection, Object>> handlers =
                    Reflect.get(Net.class, Vars.net, "serverListeners");
            next = Objects.requireNonNull(handlers.get(ConnectPacket.class));
            handlers.put(ConnectPacket.class, (con, packet) -> onConnectPacket(con, (ConnectPacket) packet));
        } catch (RuntimeException e) {
            PLog.errTag("Ingress", "No handler of Mindustry to take over: the game waits for each join check", e);
        }
    }

    private void onConnectPacket(NetConnection con, ConnectPacket packet) {
        if (held.containsKey(con)) {
            // A client connects once. Mindustry says the same to a second attempt.
            con.kick(KickReason.idInUse);
            return;
        }
        if (con.kicked || held.size() >= MAX_HELD || !enabled()) {
            next.get(con, packet);
            return;
        }

        AccessResult fast = ingress.runFastChecks(con, packet);
        // Only now: the fast checks correct the name.
        var connect = new Held(con, packet, packet.uuid, packet.usid, packet.name);
        if (fast instanceof AccessResult.Denied) {
            admit(connect, fast);
            return;
        }

        Supplier<AccessResult> checks = ingress.prepareSlowChecks(con, packet);
        Thread.ofVirtual().name("ingress").start(() -> {
            AccessResult verdict = null;
            try {
                verdict = checks.get();
            } catch (Throwable e) {
                PLog.errTag("Ingress", "Could not check a connection beside the game; checking it again", e);
            }
            AccessResult result = verdict;
            async.main(() -> finish(connect, result));
        });
        held.put(con, connect);
    }

    private boolean enabled() {
        return !config.runtime.disabledFeatures.contains(Feature.BACKGROUND_JOIN_CHECKS.key());
    }

    private void finish(Held connect, @Nullable AccessResult verdict) {
        held.remove(connect.con);
        if (connect.con.kicked || !connect.con.isConnected()) return;
        if (verdict != null && enabled()) admit(connect, verdict);
        else next.get(connect.con, connect.packet);
    }

    /** Hands the packet to Mindustry, whose handler asks {@link #verdict} before it does anything else. */
    private void admit(Held connect, AccessResult verdict) {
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
     * Kicks whom a ban was stored for just now, however far they have come: in the game, loading the
     * world, or still in check, where the lookup may have been made before the ban was there.
     */
    public void kickBanned(@Nullable String uuid, @Nullable String ip) {
        for (NetConnection con : Vars.net.getConnections()) {
            Held connect = held.get(con);
            String account = connect == null ? con.uuid : connect.uuid;
            if (account.equals(uuid) || con.address.equals(ip)) con.kick(KickReason.banned);
        }
    }

    private record Admission(Held connect, AccessResult verdict) {
    }

    /** A connection and its packet, with what the packet said when the checks were given it. */
    private record Held(NetConnection con, ConnectPacket packet, String uuid, String usid, String name) {

        private boolean isFor(NetConnection con, ConnectPacket packet) {
            return this.con == con && this.packet == packet && Objects.equals(uuid, packet.uuid)
                    && Objects.equals(usid, packet.usid) && Objects.equals(name, packet.name);
        }
    }
}
