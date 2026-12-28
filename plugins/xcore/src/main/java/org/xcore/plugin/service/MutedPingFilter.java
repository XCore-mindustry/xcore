package org.xcore.plugin.service;

import io.avaje.inject.PostConstruct;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.Vars;
import mindustry.gen.Call;
import mindustry.net.Administration.ActionType;
import mindustry.net.Administration.PlayerAction;

/** Lets muted players ping the map, without the text a ping can carry. */
@Singleton
@RequiredArgsConstructor
public class MutedPingFilter {

    private final SecurityService security;

    @PostConstruct
    public void init() {
        Vars.netServer.admins.addActionFilter(this::allow);
    }

    private boolean allow(PlayerAction action) {
        if (action.type != ActionType.pingLocation || action.pingText == null || action.pingText.isBlank()) return true;
        if (!security.checkAndNotifyMuted(action.player)) return true;

        // A filter cannot change the action, so the ping is refused and sent again without its text.
        Call.pingLocation(action.player, action.pingX, action.pingY, null);
        return false;
    }
}
