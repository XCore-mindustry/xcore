package org.xcore.plugin.startup;

import arc.util.Log;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.ScheduledTasks;
import org.xcore.plugin.database.repository.MapDataRepository;

@Singleton
@RequiredArgsConstructor
public class MapDecayScheduler {

    private static final float DECAY_INTERVAL_SECONDS = 60f * 60f;

    private final MapDataRepository mapDataRepository;
    private final Async async;
    private final ScheduledTasks tasks = new ScheduledTasks(MapDecayScheduler.class);

    public void initialize() {
        checkMapDecay("Failed to check map decay on init");
        tasks.every(DECAY_INTERVAL_SECONDS, DECAY_INTERVAL_SECONDS, () -> checkMapDecay("Failed to check map decay"));
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public void stop() {
        tasks.close();
    }

    /** Off the game thread: the daily decay updates every map, and MongoDB may not answer at all. */
    private void checkMapDecay(String failureMessage) {
        async.supply(() -> {
            mapDataRepository.checkMapDecay();
            return null;
        }).future().whenComplete((ignored, error) -> {
            if (error != null) Log.err(failureMessage, error);
        });
    }
}
