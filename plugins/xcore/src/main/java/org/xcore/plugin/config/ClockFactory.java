package org.xcore.plugin.config;

import io.avaje.inject.Bean;
import io.avaje.inject.Factory;
import jakarta.inject.Named;

import java.time.Clock;
import java.util.function.LongSupplier;

@Factory
public final class ClockFactory {
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /** Monotonic time for rate limits and TTLs, where a wall-clock jump must not count. */
    @Bean
    @Named("nanoTime")
    public LongSupplier nanoTime() {
        return System::nanoTime;
    }
}
