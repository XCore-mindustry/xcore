package org.xcore.plugin.concurrent;

import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import org.xcore.plugin.metrics.Counter;
import org.xcore.plugin.metrics.Gauge;
import org.xcore.plugin.metrics.Histogram;
import org.xcore.plugin.metrics.MetricsService;
import org.xcore.plugin.metrics.XcoreMetrics;
import org.xcore.plugin.startup.ShutdownOrder;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Bounded dispatcher for blocking storage work.
 *
 * <p>The virtual-thread executor keeps blocking I/O off the Mindustry tick
 * thread. The semaphore is intentional: virtual threads are cheap, but an
 * unavailable database must not create an unbounded number of waiting tasks.</p>
 */
@Singleton
public class StorageExecutor {
    static final int MAX_CONCURRENT_TASKS = 64;

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Semaphore permits = new Semaphore(MAX_CONCURRENT_TASKS);
    private final Gauge activeTasksGauge;
    private final Counter rejectedTasksCounter;
    private final Histogram taskDurationHistogram;

    public StorageExecutor(MetricsService metricsService) {
        this.activeTasksGauge = metricsService.gauge(XcoreMetrics.STORAGE_TASKS_ACTIVE);
        this.rejectedTasksCounter = metricsService.counter(XcoreMetrics.STORAGE_TASKS_REJECTED_TOTAL);
        this.taskDurationHistogram = metricsService.histogram(XcoreMetrics.STORAGE_TASK_DURATION_SECONDS);
    }

    /**
     * Runs a fire-and-forget task. Rejection is explicit so callers can count
     * or log dropped persistence operations instead of silently losing them.
     */
    public void execute(Runnable task) {
        Objects.requireNonNull(task, "task");
        if (!permits.tryAcquire()) {
            incrementRejected();
            throw new RejectedExecutionException("Storage executor is at capacity");
        }

        reportActive();
        try {
            executor.execute(() -> {
                long startedAt = System.nanoTime();
                try {
                    task.run();
                } finally {
                    permits.release();
                    reportActive();
                    observeDuration(startedAt);
                }
            });
        } catch (RuntimeException error) {
            permits.release();
            reportActive();
            throw error;
        }
    }

    /**
     * Starts a storage task without blocking the calling thread.
     * Rejected and failed tasks are represented by a failed future.
     */
    public <T> CompletableFuture<T> supply(Callable<T> task) {
        Objects.requireNonNull(task, "task");
        CompletableFuture<T> result = new CompletableFuture<>();

        try {
            execute(() -> {
                try {
                    result.complete(task.call());
                } catch (Throwable error) {
                    result.completeExceptionally(error);
                }
            });
        } catch (Throwable error) {
            result.completeExceptionally(error);
        }

        return result;
    }

    /** Number of tasks currently occupying storage permits. */
    public int activeTasks() {
        return MAX_CONCURRENT_TASKS - permits.availablePermits();
    }

    /** Number of task slots currently available. */
    public int availableSlots() {
        return permits.availablePermits();
    }

    private void reportActive() {
        activeTasksGauge.set(activeTasks());
    }

    private void incrementRejected() {
        rejectedTasksCounter.increment();
    }

    private void observeDuration(long startedAtNanos) {
        taskDurationHistogram.observe((System.nanoTime() - startedAtNanos) / 1_000_000_000d);
    }

    /**
     * Checks whether the backing executor service has been shut down.
     *
     * @return true if the executor is shut down
     */
    public boolean isShutdown() {
        return executor.isShutdown();
    }

    @PreDestroy(priority = ShutdownOrder.DRAIN_STORAGE)
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(3, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException interrupted) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
