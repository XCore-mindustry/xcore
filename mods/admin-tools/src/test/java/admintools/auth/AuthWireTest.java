package admintools.auth;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.xcore.protocol.packet.auth.*;

import static org.junit.jupiter.api.Assertions.*;

class AuthWireTest {
    private final Gson server = new Gson();

    @Test
    void clientWritesTheFieldsUnderstoodByTheExistingPlugin() {
        outbound(new AuthLoginPacket(5, "example", false),
                """
                {"requestId":5,"password":"example","rememberDevice":false}
                """);
        outbound(new AuthTokenLoginPacket(6, "test-token"),
                """
                {"requestId":6,"token":"test-token"}
                """);
        outbound(new AuthLogoutPacket("test-token"),
                """
                {"token":"test-token"}
                """);
    }

    private void outbound(Object packet, String expected) {
        String text = AuthWire.write(packet);
        assertEquals(JsonParser.parseString(expected), JsonParser.parseString(text));
        assertEquals(server.toJsonTree(packet), server.toJsonTree(server.fromJson(text, packet.getClass())));
    }

    @Test
    void clientReadsAllServerRepliesIncludingWideTimestamps() {
        var status = new AuthStatusPacket(true, "Example", true, false, true, 5000000000L);
        var link = new DiscordLinkInfoPacket(true, "demo-code", 1760000000123L, "");
        var result = new AuthResultPacket(42, "SUCCESS", "auth-ok", "test-token");
        for (var packet : new Object[] {status, link, result}) {
            var decoded = AuthWire.read(packet.getClass(), server.toJson(packet));
            assertEquals(server.toJsonTree(packet), server.toJsonTree(decoded));
        }
    }

    @Test
    void toleratesOldAndAdditivePayloadsWithoutActingOnTypeHints() {
        var result = AuthWire.read(AuthResultPacket.class,
                """
                {"requestId":3,"status":"WRONG_PASSWORD","message":"auth-error","additional":true}
                """);
        assertNull(result.token);
        assertNull(result.messageKey);
        assertEquals("auth-error", result.message);
        var status = AuthWire.read(AuthStatusPacket.class, "{\"class\":\"example.Ignored\",\"isAdmin\":true}");
        assertTrue(status.isAdmin);
        assertFalse(status.isDiscordLinked);
        assertEquals(0L, status.revision);
    }
}
