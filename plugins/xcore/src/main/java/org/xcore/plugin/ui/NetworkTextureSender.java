package org.xcore.plugin.ui;

import jakarta.inject.Singleton;
import mindustry.Vars;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import org.xcore.ui.texture.TextureRegistry;

import java.util.Objects;

/**
 * Streams through {@link mindustry.core.NetServer#sendTexture}. A player the server does not
 * have online yet gets nothing and the texture stays undelivered, so the next time it is shown
 * to that player once they are online, it is sent.
 */
@Singleton
public final class NetworkTextureSender implements TextureRegistry.TextureSender {
    @Override
    public void send(String connectionId, String regionName, byte[] pngBytes) {
        trySend(connectionId, regionName, pngBytes);
    }

    @Override
    public boolean trySend(String connectionId, String regionName, byte[] pngBytes) {
        Player player = Groups.player != null ? Groups.player.find(p -> Objects.equals(p.uuid(), connectionId)) : null;
        if (player == null || player.con == null || Vars.netServer == null) {
            return false;
        }
        String name = regionName.startsWith(TextureRegistry.NET_PREFIX)
                ? regionName.substring(TextureRegistry.NET_PREFIX.length())
                : regionName;
        Vars.netServer.sendTexture(player.con, name, pngBytes);
        return true;
    }
}
