package admintools.auth;

import admintools.client.ClientSession;
import arc.util.Log;
import mindustry.Vars;
import org.xcore.protocol.packet.auth.AuthResultPacket;
import org.xcore.protocol.packet.auth.AuthStatusPacket;
import org.xcore.protocol.packet.auth.DiscordLinkInfoPacket;

import java.util.function.Consumer;

/** Register once. Decode on the game thread and never include packet contents in diagnostics. */
public final class AuthNetwork {
    private AuthNetwork() {}

    public static void install(ClientSession connection, AuthManager auth) {
        listen(connection, "adm_auth_status", AuthStatusPacket.class, auth::status);
        listen(connection, "adm_auth_result", AuthResultPacket.class, auth::result);
        listen(connection, "adm_discord_link_info", DiscordLinkInfoPacket.class, auth::linkInfo);
    }

    private static <P> void listen(ClientSession connection, String name, Class<P> type, Consumer<P> receive) {
        Vars.netClient.addPacketHandler(name, text -> connection.post(() -> {
            P packet;
            try {
                packet = AuthWire.read(type, text);
            } catch (RuntimeException invalid) {
                Log.warn("[AdminTools] Invalid @ packet", name);
                return;
            }
            if (packet != null) receive.accept(packet);
        }));
    }
}
