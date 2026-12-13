package org.xcore.plugin.service;

import arc.Core;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import mindustry.core.Version;
import mindustry.gen.Groups;
import mindustry.net.Administration;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.GameThread;
import org.xcore.plugin.config.TomlXcoreConfig;

import java.nio.ByteBuffer;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import static mindustry.Vars.state;
import static org.xcore.plugin.common.PacketUtils.writeString;

@Singleton
public class ServerDiscoveryService {

    private final TomlXcoreConfig config;
    private final Async async;

    private final LongSupplier nanoTime;

    @Inject
    public ServerDiscoveryService(TomlXcoreConfig config, Async async, @Named("nanoTime") LongSupplier nanoTime) {
        this.config = config;
        this.async = async;
        this.nanoTime = nanoTime;
    }

    /**
     * How long a cached snapshot is served before a query triggers a refresh. A server list
     * showing a player count or wave up to this far behind is indistinguishable from one
     * taken a moment earlier, and it bounds how much game-thread work a flood can cause.
     */
    private static final long REFRESH_INTERVAL_NANOS = TimeUnit.MILLISECONDS.toNanos(500);

    /**
     * Sampled state, read only on the game thread. Volatile rather than atomic because
     * DiscoverySnapshot is immutable: a reader either sees a whole snapshot or none, and
     * there is exactly one writer.
     */
    private volatile DiscoverySnapshot cached;
    private volatile boolean refreshPending;

    /**
     * Runs on an ArcNet UDP thread and answers from a snapshot sampled periodically on the game
     * thread, which owns the map and the player list. Sampling per query would let anyone flood
     * the tick loop: discovery is unauthenticated UDP. Only the first query after startup waits
     * for a sample.
     */
    public void handleDiscovery(ByteBuffer buffer, Runnable respond) {
        DiscoverySnapshot snapshot = cached;
        if (snapshot == null) {
            refreshThenRespond(buffer, respond);
            return;
        }

        // Answer from what we already have, then arrange for the next query to see fresher
        // data. Refreshing after responding rather than before means the querier is never
        // made to wait for the game loop.
        writeSnapshot(buffer, snapshot);
        respond.run();

        if (isStale(snapshot)) {
            requestRefresh();
        }
    }

    private void refreshThenRespond(ByteBuffer buffer, Runnable respond) {
        async.main(() -> {
            DiscoverySnapshot snapshot = capture();
            cached = snapshot;
            writeSnapshot(buffer, snapshot);
            respond.run();
        });
    }

    /**
     * Schedules at most one refresh per interval regardless of how many queries arrive. The
     * in-flight flag is cleared inside the task rather than before it, so a refresh that
     * fails to schedule cannot wedge the cache permanently.
     */
    private void requestRefresh() {
        if (refreshPending) {
            return;
        }
        refreshPending = true;
        try {
            async.main(() -> {
                try {
                    cached = capture();
                } finally {
                    refreshPending = false;
                }
            });
        } catch (RuntimeException | Error ex) {
            refreshPending = false;
            throw ex;
        }
    }

    private boolean isStale(DiscoverySnapshot snapshot) {
        return nanoTime.getAsLong() - snapshot.capturedAtNanos() >= REFRESH_INTERVAL_NANOS;
    }

    private DiscoverySnapshot capture() {
        GameThread.report("ServerDiscoveryService.capture");
        var map = state.map;
        return new DiscoverySnapshot(
                Administration.Config.serverName.string(),
                Administration.Config.desc.string().equals("off") ? "" : Administration.Config.desc.string(),
                // state.map is null until the world finishes loading on a dedicated server.
                map == null ? "" : map.name(),
                Core.settings.getInt("totalPlayers", Groups.player.size()),
                state.wave,
                state.rules.mode().ordinal(),
                config.server.playerLimit > 0 ? config.server.playerLimit + Groups.player.count(player -> player.admin) : 0,
                state.rules.modeName,
                nanoTime.getAsLong()
        );
    }

    private void writeSnapshot(ByteBuffer buffer, DiscoverySnapshot snapshot) {
        writeString(buffer, snapshot.serverName(), 100);
        writeString(buffer, snapshot.map(), 64);

        buffer.putInt(snapshot.totalPlayers());
        buffer.putInt(snapshot.wave());
        buffer.putInt(Version.build);
        writeString(buffer, Version.type);

        buffer.put((byte) snapshot.mode());
        buffer.putInt(snapshot.playerLimit());

        writeString(buffer, snapshot.description(), 200);
        if (snapshot.modeName != null) {
            writeString(buffer, snapshot.modeName, 50);
        }

        buffer.position(0);
    }

    private record DiscoverySnapshot(
            String serverName,
            String description,
            String map,
            int totalPlayers,
            int wave,
            int mode,
            int playerLimit,
            String modeName,
            long capturedAtNanos
    ) {
    }
}
