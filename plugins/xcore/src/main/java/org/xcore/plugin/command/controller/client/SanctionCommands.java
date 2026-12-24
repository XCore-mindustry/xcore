package org.xcore.plugin.command.controller.client;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.permission.TargetHierarchy;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.service.moderation.ModerationResult;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;

import static com.ospx.flubundle.Bundle.args;

/** What the in-game sanction commands share: finding a player the actor may act on, and the reply. */
@Singleton
@RequiredArgsConstructor
class SanctionCommands {
    private final FindService find;
    private final SessionService sessionService;
    private final TargetHierarchy hierarchy;
    private final Async async;

    /** Resolves once, so the action uses the same player the hierarchy authorized. An unknown player is null. */
    void guarded(Session actor, String target, String node, Consumer<PlayerData> action) {
        async.onMain(find.resolvePlayerDataAsync(target), (data, error) -> {
            if (sessionService.get(actor.data.uuid) != actor) return;
            if (error != null) {
                PLog.err("Moderation lookup of '" + target + "' failed", error);
                actor.locale().send("error-processing-request", args());
                return;
            }
            hierarchy.whenAllowed(actor, () -> data == null ? null : data.uuid, node,
                    () -> action.accept(data), () -> actor.locale().send(TargetHierarchy.DENIED_KEY, args()));
        });
    }

    /** Back on the game thread, tells the actor how the action went. */
    <T> void reply(Localization local, CompletionStage<ModerationResult<T>> action, Consumer<T> onSuccess) {
        async.onMain(action, (result, error) -> {
            if (error != null) {
                PLog.err("Moderation action failed", error);
                local.send("error-processing-request", args());
            } else if (result.isSuccess()) {
                onSuccess.accept(result.getData().get());
            } else {
                local.send(result.isPlayerNotFound() ? "error-player-not-found" : "error-processing-request", args());
            }
        });
    }
}
