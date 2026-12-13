package org.xcore.plugin.service.network;

import com.google.gson.Gson;
import org.xcore.plugin.config.TomlXcoreConfig;

/** Wires a real {@link RedisNetworkBackend} the way the bean graph does, for tests against a live Redis. */
final class RedisNetworkBackendFixture {
    private RedisNetworkBackendFixture() {
    }

    static RedisNetworkBackend create(TomlXcoreConfig config) {
        Gson gson = RedisNetworkBackend.createRedisGson();
        var health = new RedisTransportHealth();
        return new RedisNetworkBackend(config, gson, new RedisProtocolRouteAdapter(), new RedisStreamSupport(config),
                new RedisRpcTracker(gson), new RedisConnectionManager(config, health), health);
    }
}
