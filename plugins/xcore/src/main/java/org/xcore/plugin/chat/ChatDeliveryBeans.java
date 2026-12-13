package org.xcore.plugin.chat;

import io.avaje.inject.Bean;
import io.avaje.inject.Factory;
import jakarta.inject.Named;
import org.xcore.plugin.concurrent.ScheduledTasks;

@Factory
public final class ChatDeliveryBeans {

    @Bean(destroyMethod = "close")
    @Named("chatDelivery")
    public ScheduledTasks chatDeliveryTasks() {
        return new ScheduledTasks(ChatDeliveryService.class);
    }
}
