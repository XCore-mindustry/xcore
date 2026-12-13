package org.xcore.plugin.event.handler;

import mindustry.gen.Player;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.enums.IdentityDisplayMode;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.session.SessionService;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerJoinLeaveV1;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConnectionAnnouncementsTest {
    @Test
    void localAndNetworkAnnouncementsUseTheSameIdentityFallback() {
        var sessions = mock(SessionService.class);
        var network = mock(NetworkService.class);
        var config = new TomlXcoreConfig();
        config.server.name = "mini-pvp";
        var announcements = new ConnectionAnnouncements(sessions, network, config);
        var player = mock(Player.class);
        when(player.plainName()).thenReturn("Sam");
        when(player.coloredName()).thenReturn("[red]Sam");
        var data = new PlayerData("id", true);
        data.pid = 7;
        data.identityDisplayMode = IdentityDisplayMode.BOTH;
        data.username = " ";

        announcements.publish(player, data, true);
        verify(sessions).broadcast(eq("player-joined-pid"), anyMap());
        verify(network).post(new PlayerJoinLeaveV1("Sam #7", "mini-pvp", true));

        data.username = "sam";
        announcements.publish(player, data, false);
        verify(sessions).broadcast(eq("player-left-both"), anyMap());
        verify(network).post(new PlayerJoinLeaveV1("Sam @sam #7", "mini-pvp", false));
    }
}
