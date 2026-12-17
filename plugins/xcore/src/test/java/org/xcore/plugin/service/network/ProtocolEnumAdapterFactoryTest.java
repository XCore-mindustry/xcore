package org.xcore.plugin.service.network;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerPresenceChangedV1;
import org.xcore.protocol.generated.messages.identity.PlayerPresenceChangedV1State;

import static org.assertj.core.api.Assertions.assertThat;

class ProtocolEnumAdapterFactoryTest {

    private final Gson gson = RedisNetworkBackend.createRedisGson();

    @Test
    void generatedEnumsTravelAsTheirWireValues() {
        var event = new PlayerPresenceChangedV1("u", 1, "Ann", "hub", PlayerPresenceChangedV1State.MOVED, "pvp", true);
        String json = gson.toJson(event);
        assertThat(json).contains("\"state\":\"moved\"");
        assertThat(gson.fromJson(json, PlayerPresenceChangedV1.class)).isEqualTo(event);
    }

    @Test
    void anUnknownValueReadsAsNull() {
        assertThat(gson.fromJson("\"sideways\"", PlayerPresenceChangedV1State.class)).isNull();
    }
}
