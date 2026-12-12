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

    /** Wall-clock time in the server's own zone, for times people read and plan by. */
    @Bean
    @Named("serverZone")
    public Clock serverZoneClock() {
        return Clock.systemDefaultZone();
    }

    /** Monotonic time for rate limits and TTLs, where a wall-clock jump must not count. */
    @Bean
    @Named("nanoTime")
    public LongSupplier nanoTime() {
        return System::nanoTime;
    }
}
