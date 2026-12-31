package org.xcore.scene;

import arc.Events;
import arc.func.Cons;
import arc.util.Timer;
import mindustry.game.EventType.PlayerConnectionConfirmed;
import mindustry.game.EventType.PlayerLeave;
import mindustry.net.NetConnection;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static mindustry.Vars.net;

/**
 * Players who come along from the world before. In a world with pictures the game makes them connect
 * anew: it reports a {@code PlayerJoin} for people who never left, and no {@code PlayerLeave} for
 * one who quits while loading. This sets both right. It outlives the stage, as a scene can be closed
 * while somebody is still loading.
 */
final class Returning {
    private static final float WATCH_SECONDS = 0.1f;

    private final Set<NetConnection> loading;
    private final Cons<PlayerConnectionConfirmed> opened = event -> opened(event.player.con);
    private final Timer.Task watch;

    private Returning(Set<NetConnection> loading) {
        this.loading = loading;
        Events.on(PlayerConnectionConfirmed.class, opened);
        watch = Timer.schedule(this::watch, WATCH_SECONDS, WATCH_SECONDS);
    }

    /** Looks after everyone who is about to receive the world that has just loaded. */
    static void expect() {
        Set<NetConnection> loading = new HashSet<>();
        for (NetConnection connection : net.getConnections()) {
            if (connection.hasConnected && !connection.player.isAdded()) loading.add(connection);
        }
        if (!loading.isEmpty()) new Returning(loading);
    }

    private void opened(NetConnection connection) {
        if (loading.remove(connection)) connection.hasConnected = true;
    }

    private void watch() {
        for (NetConnection connection : List.copyOf(loading)) {
            if (!connection.hasDisconnected) continue;
            loading.remove(connection);
            if (connection.hasConnected) continue;
            connection.hasConnected = true; // a stage installed after this one looks after them too: one leave is enough
            Events.fire(new PlayerLeave(connection.player));
        }
        if (loading.isEmpty()) {
            watch.cancel();
            Events.remove(PlayerConnectionConfirmed.class, opened);
        }
    }
}
