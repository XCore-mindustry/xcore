package org.xcore.plugin.concurrent;

import io.avaje.inject.Bean;
import io.avaje.inject.Factory;

@Factory
public final class ConcurrencyFactory {
    @Bean
    public MainThreadDispatcher mainThreadDispatcher() {
        return MainThreadDispatcher.mindustry();
    }
}
