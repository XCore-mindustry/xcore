package org.xcore.plugin.sync;

import arc.ApplicationListener;
import arc.Core;
import arc.struct.Seq;
import arc.util.Log;
import arc.util.Time;
import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import mindustry.Vars;
import mindustry.core.NetServer;
import mindustry.game.Team;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.net.Administration.Config;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.enums.Feature;
import org.xcore.plugin.startup.ShutdownOrder;

import java.io.IOException;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Sends entity snapshots and build plans to a few players at a time, and block states a few blocks at a time.
 * {@code NetServer.sync} sends everything to everyone in the same tick, which with many units,
 * buildings and players makes that tick several times too long.
 *
 * <p>Mindustry's own sending is held back only while this class works. When it is switched off, fails
 * or stops, Mindustry sends again from the next tick on.
 */
@Singleton
public class SpreadSync implements ApplicationListener {
    /** With a shorter {@code snapshotInterval} there are no ticks to spread anything over. */
    private static final int MIN_INTERVAL = 50;

    private final TomlXcoreConfig config;
    private final LongSupplier nanoTime;
    private final PlayerRotation rotation = new PlayerRotation();
    private final BlockSync blocks = new BlockSync();
    /** Created in the first tick: it needs a private field of Mindustry, and without it Mindustry goes on alone. */
    private PlanSync plans;
    /** What this class last left in {@code NetServer.snapshotSyncTime}; any other value is Mindustry's. */
    private long held;
    private long stateSent;
    private boolean active;
    private volatile boolean stopped;

    public SpreadSync(TomlXcoreConfig config, @Named("nanoTime") LongSupplier nanoTime) {
        this.config = config;
        this.nanoTime = nanoTime;
    }

    /** Runs after {@code NetServer.update}, so players get the positions of the tick that just ended. */
    @PostConstruct
    public void start() {
        Core.app.addListener(this);
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public void stop() {
        stopped = true;
    }

    @Override
    public void update() {
        if (stopped || !Vars.state.isGame() || !Vars.net.server()
                || config.runtime.disabledFeatures.contains(Feature.SPREAD_SYNC.key())) {
            release();
            return;
        }
        try {
            long now = nanoTime.getAsLong() / 1_000_000;
            int interval = Config.snapshotInterval.num();
            if (interval < MIN_INTERVAL) releaseSnapshots();
            else sendSnapshots(Vars.netServer, now, interval);
            blocks.update(now);
            if (plans == null) plans = new PlanSync();
            plans.update(now, Groups.player.copy().list());
        } catch (IOException | RuntimeException | LinkageError e) {
            stopped = true;
            release();
            Log.err("Cannot spread the synchronisation over the ticks; Mindustry sends everything itself until the next restart", e);
        }
    }

    private void release() {
        releaseSnapshots();
        blocks.release();
    }

    /** Lets Mindustry send to everyone in the next tick. */
    private void releaseSnapshots() {
        if (active) Vars.netServer.snapshotSyncTime = 0;
        active = false;
        held = -1;
    }

    private void sendSnapshots(NetServer server, long now, int interval) throws IOException {
        if (server.snapshotSyncTime != held) {
            // Mindustry sent to everyone: this is the first tick, or the last one was longer than the interval.
            stateSent = now - Time.timeSinceMillis(server.snapshotSyncTime);
            rotation.allServed(stateSent);
        }
        active = true;
        if (now - stateSent >= interval) {
            server.writeStateSnapshot();
            stateSent = now;
        }
        Seq<Player> online = Groups.player.copy().retainAll(p -> !p.isLocal() && p.con != null && p.con.hasConnected);
        List<Player> due = rotation.next(now, interval, online.list());
        if (!due.isEmpty()) sendEntities(server, Seq.with(due));
        server.snapshotSyncTime = held = Time.millis();
    }

    private static void sendEntities(NetServer server, Seq<Player> players) throws IOException {
        for (Player player : players) {
            if (player.con.localEntities.size > 0) server.writeCustomEntitySnapshot(player, player.con.localEntities);
        }
        while (!players.isEmpty()) {
            // Only fog hides units from a team; without it one snapshot fits all.
            Team team = players.first().team();
            Seq<Player> sameView = players.select(p -> p.team() == team || !Vars.state.rules.fog);
            server.writeEntitySnapshotsTeam(team, sameView);
            players.removeAll(sameView);
        }
    }
}
