package org.xcore.plugin.concurrent;

import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.metrics.DefaultMetricsService;
import org.xcore.plugin.metrics.LocalMetricRegistry;

/** A real {@link StorageExecutor} on virtual threads, with telemetry off. Callers shut it down. */
public final class RealStorageExecutor {

    private RealStorageExecutor() {
    }

    public static StorageExecutor create() {
        return new StorageExecutor(new DefaultMetricsService(new LocalMetricRegistry(), new TomlXcoreConfig()));
    }
}
