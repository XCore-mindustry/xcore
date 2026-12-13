package org.xcore.plugin.concurrent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.metrics.DefaultMetricsService;
import org.xcore.plugin.metrics.LocalMetricRegistry;
import org.xcore.plugin.metrics.XcoreMetrics;
import org.xcore.protocol.generated.shared.MetricSampleV1;
import org.xcore.protocol.generated.shared.MetricSampleV1Type;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StorageExecutorTest {
    private StorageExecutor executor;

    @AfterEach
    void tearDown() {
        if (executor != null) {
            executor.shutdown();
        }
    }

    @Test
    void supplyRunsOffCallerThreadAndReturnsValue() throws Exception {
        executor = RealStorageExecutor.create();
        String caller = Thread.currentThread().getName();

        var result = executor.supply(() -> Thread.currentThread().getName());

        assertThat(result.get(1, TimeUnit.SECONDS)).isNotEqualTo(caller);
        awaitActiveTasks(executor, 0);
    }

    @Test
    void capacityRejectsWithoutCreatingUnboundedQueue() throws Exception {
        executor = RealStorageExecutor.create();
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch finished = holdEveryPermit(executor, release);

        assertThatThrownBy(() -> executor.execute(() -> {}))
                .isInstanceOf(RejectedExecutionException.class);
        release.countDown();
        assertThat(finished.await(1, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void supplyPropagatesTaskFailure() {
        executor = RealStorageExecutor.create();

        var result = executor.supply(() -> {
            throw new IllegalStateException("database unavailable");
        });

        assertThat(result).failsWithin(1, TimeUnit.SECONDS)
                .withThrowableThat()
                .withMessageContaining("database unavailable");
    }

    @Test
    void storageMetricsTrackActiveRejectedAndDuration() throws Exception {
        LocalMetricRegistry registry = new LocalMetricRegistry();
        executor = new StorageExecutor(new DefaultMetricsService(registry, enabledConfig()));

        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        executor.execute(() -> {
            try {
                release.await();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                finished.countDown();
            }
        });

        // One permit is held; the active gauge must reflect that.
        assertThat(sampleByName(registry.snapshot(), XcoreMetrics.STORAGE_TASKS_ACTIVE.name()).value()).isEqualTo(1d);

        release.countDown();
        assertThat(finished.await(1, TimeUnit.SECONDS)).isTrue();
        awaitGauge(registry, XcoreMetrics.STORAGE_TASKS_ACTIVE.name(), 0d);

        List<MetricSampleV1> samples = registry.snapshot();
        MetricSampleV1 duration = sampleByName(samples, XcoreMetrics.STORAGE_TASK_DURATION_SECONDS.name());
        assertThat(duration.type()).isEqualTo(MetricSampleV1Type.HISTOGRAM);
        assertThat(duration.count()).isEqualTo(1L);
        assertThat(duration.sum()).isGreaterThanOrEqualTo(0d);

        // With every permit held, a further task cannot start and must be rejected explicitly.
        CountDownLatch releaseAll = new CountDownLatch(1);
        CountDownLatch allFinished = holdEveryPermit(executor, releaseAll);
        assertThatThrownBy(() -> executor.execute(() -> {
        })).isInstanceOf(RejectedExecutionException.class);
        MetricSampleV1 rejected = sampleByName(registry.snapshot(), XcoreMetrics.STORAGE_TASKS_REJECTED_TOTAL.name());
        assertThat(rejected.value()).isEqualTo(1d);

        releaseAll.countDown();
        assertThat(allFinished.await(1, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void slowStorageTasksDoNotBlockCallerOrSaturateUnbounded() throws Exception {
        // Chaos guard: a storage task that stalls for seconds must never block the
        // calling (main) thread and must not grow an unbounded waiting queue.
        executor = RealStorageExecutor.create();

        long callerStart = System.nanoTime();
        CompletableFuture<String> slow = executor.supply(() -> {
            Thread.sleep(1_500);
            return "stored";
        });
        long callerBlockedMillis = (System.nanoTime() - callerStart) / 1_000_000;

        assertThat(callerBlockedMillis).isLessThan(1_000);
        assertThat(slow.get(3, TimeUnit.SECONDS)).isEqualTo("stored");
        awaitActiveTasks(executor, 0);
    }

    /** Fills every permit with a task that waits for {@code release}; the returned latch opens when all finish. */
    private static CountDownLatch holdEveryPermit(StorageExecutor executor, CountDownLatch release) throws InterruptedException {
        int permits = StorageExecutor.MAX_CONCURRENT_TASKS;
        CountDownLatch started = new CountDownLatch(permits);
        CountDownLatch finished = new CountDownLatch(permits);
        for (int i = 0; i < permits; i++) {
            executor.execute(() -> {
                started.countDown();
                try {
                    release.await();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } finally {
                    finished.countDown();
                }
            });
        }
        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
        return finished;
    }

    private static void awaitActiveTasks(StorageExecutor executor, int expected) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 1_000;
        while (System.currentTimeMillis() < deadline && executor.activeTasks() != expected) {
            Thread.sleep(10);
        }
        assertThat(executor.activeTasks()).isEqualTo(expected);
    }

    private static void awaitGauge(LocalMetricRegistry registry, String name, double expected) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 2_000;
        while (System.currentTimeMillis() < deadline) {
            if (sampleByName(registry.snapshot(), name).value() == expected) {
                return;
            }
            Thread.sleep(10);
        }
        assertThat(sampleByName(registry.snapshot(), name).value()).isEqualTo(expected);
    }

    private static MetricSampleV1 sampleByName(List<MetricSampleV1> samples, String name) {
        return samples.stream()
                .filter(sample -> sample.name().equals(name))
                .findFirst()
                .orElseThrow();
    }

    private static TomlXcoreConfig enabledConfig() {
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.telemetry.enabled = true;
        return config;
    }
}
