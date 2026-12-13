package org.xcore.plugin.service;

import arc.Core;
import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import org.xcore.plugin.concurrent.MainThreadDispatcher;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.rating.ladder.LadderService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.protocol.generated.messages.server.ServerMessages.PlayerDataCacheReloadCommandV1;

/** Updates live sessions and cached standings only after the merge succeeds. */
@Singleton
@RequiredArgsConstructor
class AccountMergeRefresh {
    private final SessionService sessionService;
    private final PlayerDisplayService playerDisplayService;
    private final NetworkService networkService;
    private final TopMenuCacheService topMenuCacheService;
    private final LadderService ladderService;
    private final TomlXcoreConfig config;

    void afterMerge(PlayerData source, PlayerData target, AccountMergePlan plan) {
        MainThreadDispatcher.mindustry().execute(() -> plan.applyTo(source, target));
        handleOnlinePlayers(plan.sourceBefore().uuid, plan.targetWorking());

        // Sync cluster via Redis
        try {
            networkService.post(new PlayerDataCacheReloadCommandV1(config.server != null ? config.server.name : "server"));
        } catch (Exception e) {
            Log.warn("Failed to publish PlayerDataCacheReloadCommandV1: @", e.getMessage());
        }

        // Invalidate top menu cache and re-read the standings this server has cached
        topMenuCacheService.invalidateAllAsync();
        try {
            ladderService.reloadCaches();
        } catch (RuntimeException e) {
            Log.warn("Failed to reload ladder standings after merge: @", e.getMessage());
        }
    }

    private void handleOnlinePlayers(String oldSourceUuid, PlayerData targetData) {
        // Read once: Core.app is cleared during shutdown, so re-reading it after the null
        // check could hand the task to a dead application.
        var app = Core.app;
        if (app == null) return;

        // This is reached from mergeAsync, which runs on a plain CompletableFuture pool.
        // Groups.player, the session cache and session.data all belong to the game thread,
        // so the whole method is marshalled rather than just the two calls that already
        // were - the Groups lookups and the session.data swap above used to happen on the
        // merge thread while the tick loop was reading them.
        app.post(() -> {
            // Kick source if currently connected
            Player sourcePlayer = Groups.player.find(p -> oldSourceUuid.equals(p.uuid()));
            if (sourcePlayer != null && sourcePlayer.con != null) {
                sourcePlayer.con.kick(
                        "Ваш аккаунт был объединен с аккаунтом #" + targetData.pid + ". Пожалуйста, перезайдите с нового аккаунта.");
            }

            // Refresh target if currently connected
            Player targetPlayer = Groups.player.find(p -> targetData.uuid.equals(p.uuid()));
            if (targetPlayer != null) {
                Session targetSession = sessionService.get(targetData.uuid);
                if (targetSession != null) {
                    targetSession.data = targetData;
                    playerDisplayService.refresh(targetSession);
                }
            }
        });
    }
}
