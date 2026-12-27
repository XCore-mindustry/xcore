package org.xcore.plugin.service.network;

import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.protocol.generated.messages.chat.ChatMessages.ChatGlobalV1;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisStreamConsumersTest {
    private final TomlXcoreConfig config = new TomlXcoreConfig();
    private final RedisConnectionManager connections = mock(RedisConnectionManager.class);

    @Test
    @DisplayName("a disconnect ends a reclaim loop that sleeps between two polls")
    @Timeout(30)
    @SuppressWarnings("unchecked")
    void interruptEndsAnIdleReclaimLoop() throws Exception {
        RedisClient client = mock(RedisClient.class);
        StatefulRedisConnection<String, String> connection = mock(StatefulRedisConnection.class);
        RedisCommands<String, String> commands = mock(RedisCommands.class);
        when(connections.awaitClient()).thenReturn(client);
        when(client.connect()).thenReturn(connection);
        when(connection.sync()).thenReturn(commands);
        // The consume loop of the subscription hands over to an interrupt at once and is not what is tested.
        when(commands.xreadgroup(any(), any(), any())).thenAnswer(_ -> {
            Thread.currentThread().interrupt();
            return List.of();
        });
        var consumers = consumers();
        consumers.subscribe(List.of("stream"), ChatGlobalV1.class, _ -> { });
        verify(commands, timeout(5_000).atLeastOnce()).xautoclaim(anyString(), any());
        verify(connection, timeout(5_000)).close();

        consumers.interruptSubscribers();

        verify(connection, timeout(1_000).times(2)).close();
    }

    @Test
    @DisplayName("a subscription made during a disconnect is still ended by the next one")
    @Timeout(60)
    void subscriptionDuringInterruptIsNotForgotten() throws Exception {
        var waiting = new AtomicInteger();
        when(connections.awaitClient()).thenAnswer(_ -> {
            waiting.incrementAndGet();
            try {
                new CountDownLatch(1).await();
                return null;
            } finally {
                waiting.decrementAndGet();
            }
        });
        config.transport.redis.reclaim.enabled = false;
        var consumers = consumers();
        var subscribing = new AtomicBoolean(true);
        Thread disconnects = Thread.startVirtualThread(() -> {
            while (subscribing.get()) consumers.interruptSubscribers();
        });
        for (int i = 0; i < 5_000; i++) consumers.subscribe(List.of("stream"), ChatGlobalV1.class, _ -> { });
        subscribing.set(false);
        disconnects.join();

        consumers.interruptSubscribers();

        // A thread that was not reached may still be on its way to the wait, so one look is not enough.
        int quiet = 0;
        for (int i = 0; i < 100 && quiet < 10; i++) {
            Thread.sleep(50);
            quiet = waiting.get() == 0 ? quiet + 1 : 0;
        }
        assertThat(quiet).as("looks in a row without a waiting listener").isEqualTo(10);
        assertThat(consumers.metrics().threads()).isZero();
    }

    private RedisStreamConsumers consumers() {
        var gson = RedisNetworkBackend.createRedisGson();
        return new RedisStreamConsumers(config, gson, new RedisProtocolRouteAdapter(), new RedisEnvelopeFactory(config, gson),
                new RedisStreamSupport(config), new RedisRpcTracker(gson), connections, new RedisTransportHealth());
    }
}
