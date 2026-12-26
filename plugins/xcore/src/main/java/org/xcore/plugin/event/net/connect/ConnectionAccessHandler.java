package org.xcore.plugin.event.net.connect;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.net.NetConnection;
import mindustry.net.Packets;
import org.xcore.plugin.security.ingress.AccessResult;
import org.xcore.plugin.security.ingress.ConnectScreening;

@Singleton
@RequiredArgsConstructor
public class ConnectionAccessHandler {

    private final ConnectScreening screening;

    public boolean allow(NetConnection con, Packets.ConnectPacket packet) {
        AccessResult result = screening.verdict(con, packet);

        if (result instanceof AccessResult.Denied(String reason, boolean silent, long kickDuration)) {
            if (silent) {
                con.close();
            } else {
                con.kick(reason, kickDuration);
            }
            return false;
        }

        return true;
    }
}
