package org.xcore.plugin.startup;

import org.junit.jupiter.api.Test;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.DeferredStorageExecutor;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.junit.WithHeadlessWorld;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class MapDecaySchedulerTest {
    private static final float HOUR_SECONDS = 60f * 60f;

    @Test
    @WithHeadlessWorld
    void theGameThreadNeverRunsTheDecayAndAFailureKeepsTheHourlyCheck(HeadlessWorld world) {
        var timer = world.timer();
        var storage = new DeferredStorageExecutor();
        var maps = mock(MapDataRepository.class);
        doThrow(new IllegalStateException("MongoDB is down")).when(maps).checkMapDecay();
        var scheduler = new MapDecayScheduler(maps, new Async(storage.executor(), Runnable::run));

        scheduler.initialize();
        verifyNoInteractions(maps);
        storage.runAll();
        verify(maps).checkMapDecay();

        timer.advance(HOUR_SECONDS);
        verifyNoMoreInteractions(maps);
        storage.runAll();
        verify(maps, times(2)).checkMapDecay();

        scheduler.stop();
    }
}
