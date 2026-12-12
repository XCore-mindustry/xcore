package org.xcore.plugin.service;

import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.game.EventType;
import mindustry.gen.Groups;
import org.xcore.plugin.concurrent.ScheduledTasks;
import org.xcore.plugin.event.EventSubscriptions;
import org.xcore.plugin.startup.ShutdownOrder;

@Singleton
@RequiredArgsConstructor
public class MuteCacheLifecycle {
    private final SecurityService security;
    private final EventSubscriptions subscriptions = new EventSubscriptions();
    private final ScheduledTasks tasks = new ScheduledTasks(MuteCacheLifecycle.class);

    @PostConstruct
    public void start() {
        subscriptions.on(EventType.PlayerJoin.class, e -> security.preload(e.player.uuid()));
        subscriptions.on(EventType.PlayerLeave.class, e -> security.invalidateMute(e.player.uuid()));
        tasks.every(0f, 5f, () -> Groups.player.each(player -> security.preload(player.uuid())));
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public void stop() {
        subscriptions.close();
        tasks.close();
    }
}
