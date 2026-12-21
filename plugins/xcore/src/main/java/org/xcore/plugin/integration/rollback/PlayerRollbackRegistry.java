package org.xcore.plugin.integration.rollback;

import arc.util.Log;
import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import mindustry.game.EventType;
import mindustry.gen.Player;
import org.xcore.plugin.concurrent.GameThread;
import org.xcore.plugin.event.EventSubscriptions;
import org.xcore.plugin.startup.ShutdownOrder;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Lets moderation roll a player back without depending on the plugin that keeps the history. One provider, last
 * registration wins; closing a replaced registration cannot remove its successor.
 */
@Singleton
public class PlayerRollbackRegistry {
    private final AtomicReference<PlayerRollbackProvider> provider = new AtomicReference<>();
    private final AtomicLong world = new AtomicLong();
    private final EventSubscriptions subscriptions = new EventSubscriptions();

    private boolean stopped;

    @PostConstruct
    public void init() {
        subscriptions.on(EventType.WorldLoadEvent.class, event -> world.incrementAndGet());
    }

    /**
     * Moves on every world load. A request captures it when it arrives and rolls back only if it has not moved:
     * a rollback asked for on one map must never run on the next.
     */
    public long world() {
        return world.get();
    }

    public synchronized Registration register(PlayerRollbackProvider value) {
        Objects.requireNonNull(value, "provider");
        if (stopped) throw new IllegalStateException("Player rollback registry stopped");
        // A wrapper makes even repeated registrations of the same instance distinct owners.
        PlayerRollbackProvider owner = value::rollback;
        provider.set(owner);
        return () -> provider.compareAndSet(owner, null);
    }

    /** Whether a rollback can run at all, for the features a server announces. */
    public boolean available() {
        return provider.get() != null;
    }

    /** How many buildings changed, or a negative number when no rollback ran. */
    public int rollback(Player admin, String uuid, String name, int pid) {
        GameThread.require("PlayerRollbackRegistry.rollback");
        var current = provider.get();
        if (current == null) return -1;
        try {
            return current.rollback(admin, uuid, name, pid);
        } catch (RuntimeException | LinkageError error) {
            Log.err("Player rollback failed", error);
            return -1;
        }
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public synchronized void stop() {
        stopped = true;
        provider.set(null);
        subscriptions.close();
    }

    public interface Registration extends AutoCloseable {
        @Override
        void close();
    }
}
