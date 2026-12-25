package org.xcore.plugin.service.network;

import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;

/** An established Redis client with its text and binary connections. */
record RedisLink(RedisClient client,
                 StatefulRedisConnection<String, String> connection,
                 StatefulRedisConnection<String, byte[]> binaryConnection) {

    /** Blocks until Redis answers or the attempt fails. */
    static RedisLink open(String url) {
        RedisClient client = RedisClient.create(url);
        try {
            return new RedisLink(client, client.connect(),
                    client.connect(RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE)));
        } catch (RuntimeException e) {
            client.shutdown();
            throw e;
        }
    }

    void close() {
        binaryConnection.close();
        connection.close();
        client.shutdown();
    }
}
