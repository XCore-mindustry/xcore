package org.xcore.plugin.event.handler;

import arc.util.Log;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Player;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.enums.IdentityDisplayMode;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.session.SessionService;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerJoinLeaveV1;

import static com.ospx.flubundle.Bundle.args;

@RequiredArgsConstructor
final class ConnectionAnnouncements {
    private final SessionService sessionService;
    private final NetworkService network;
    private final TomlXcoreConfig config;

    void publish(Player player, PlayerData data, boolean joined) {
        String action = joined ? "joined" : "left";
        if (data.username != null && !data.username.isEmpty()) {
            Log.info("@ [@] #@ @ @", player.plainName(), data.username, data.pid, player.uuid(), action);
        } else {
            Log.info("@ #@ @ @", player.plainName(), data.pid, player.uuid(), action);
        }

        IdentityDisplayMode mode = resolveEffectiveDisplayMode(data);
        String key = switch (mode) {
            case USERNAME -> joined ? "player-joined-username" : "player-left-username";
            case BOTH -> joined ? "player-joined-both" : "player-left-both";
            case NONE -> joined ? "player-joined-none" : "player-left-none";
            case PID -> joined ? "player-joined-pid" : "player-left-pid";
        };

        sessionService.broadcast(key, args(
                "nickname", player.coloredName(),
                "pid", data.pid,
                "username", data.username != null ? data.username : ""
        ));
        String plain = player.plainName();
        String identity = switch (mode) {
            case USERNAME -> plain + " @" + data.username;
            case BOTH -> plain + " @" + data.username + " #" + data.pid;
            case NONE -> plain;
            case PID -> plain + " #" + data.pid;
        };
        network.post(new PlayerJoinLeaveV1(identity, config.server.name, joined));
    }

    private IdentityDisplayMode resolveEffectiveDisplayMode(PlayerData data) {
        IdentityDisplayMode mode = data.identityDisplayMode != null ? data.identityDisplayMode : IdentityDisplayMode.PID;
        boolean hasUsername = data.username != null && !data.username.isBlank();

        if (!hasUsername && (mode == IdentityDisplayMode.USERNAME || mode == IdentityDisplayMode.BOTH)) {
            return IdentityDisplayMode.PID;
        }
        return mode;
    }
}
