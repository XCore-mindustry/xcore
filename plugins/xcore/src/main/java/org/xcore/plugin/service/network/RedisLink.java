package org.xcore.plugin.service.network;

import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;

import java.time.Duration;

/** An established Redis client with its text and binary connections. */
record RedisLink(RedisClient client,
                 StatefulRedisConnection<String, String> connection,
                 StatefulRedisConnection<String, byte[]> binaryConnection) {

    /** Longer than a sender waits for Redis to confirm an event. */
    private static final Duration CLOSE_DELAY = Duration.ofSeconds(5);

    /** Blocks until Redis answers or the attempt fails. */
    static RedisLink open(String url) {
        RedisClient client = RedisClient.create(url);
        try {
            return new RedisLink(client, client.connect(),
                    client.connect(RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE)));
        } catch (Throwable e) {
            client.shutdown();
            throw e;
        }
    }

    /** Closes in the background once the commands already on their way have had time to be answered. */
    void closeLater() {
        Thread.ofVirtual().name("redis-link-close").start(() -> {
            try {
                Thread.sleep(CLOSE_DELAY);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            close();
        });
    }

    void close() {
        binaryConnection.close();
        connection.close();
        client.shutdown();
    }
}
