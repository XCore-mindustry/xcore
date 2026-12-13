package org.xcore.plugin.config;

import java.time.Clock;
import java.util.function.LongSupplier;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Clocks for tests that move time by hand. */
public final class TestClocks {

    private TestClocks() {
    }

    /** A clock whose {@link Clock#millis()} reads {@code millis}; nothing else is stubbed. */
    public static Clock millis(LongSupplier millis) {
        Clock clock = mock(Clock.class);
        when(clock.millis()).thenAnswer(invocation -> millis.getAsLong());
        return clock;
    }
}
