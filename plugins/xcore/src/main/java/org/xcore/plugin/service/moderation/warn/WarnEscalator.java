package org.xcore.plugin.service.moderation.warn;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.database.repository.MuteDataRepository;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.Punishment;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.service.moderation.ModerationResult;
import org.xcore.plugin.service.moderation.ModerationService;
import org.xcore.plugin.service.moderation.warn.WarnEscalation.Outcome;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;

/** Gives the punishment the {@link WarnLadder} asks for, as an ordinary mute or ban. */
@Singleton
@RequiredArgsConstructor
public class WarnEscalator {
    private final WarnLadder ladder;
    private final ModerationService moderation;
    private final MuteDataRepository mutes;
    private final BanDataRepository bans;
    private final Async async;

    /**
     * Punishes the player if they have enough active warns, in the name of whoever gave the last
     * one. Completes with null when no step is reached. Never fails: the warn is stored by now, so
     * a punishment that could not be given is an {@link Outcome}, not an error.
     */
    CompletableFuture<@Nullable WarnEscalation> escalate(PlayerData player, IssuedWarn issued, ModerationActor actor) {
        var step = ladder.stepFor(issued.activeWarns()).orElse(null);
        if (step == null) return CompletableFuture.completedFuture(null);
        return async.supply(() -> standing(player.uuid, step)).future()
                .thenCompose(standing -> standing != null
                        ? CompletableFuture.completedFuture(new WarnEscalation(step.punishment(), Outcome.KEPT, standing.expireDate))
                        : punish(player, step, actor, reason(issued)))
                .exceptionally(error -> {
                    PLog.err("Could not give the punishment for warn " + issued.warn().warnId, error);
                    return new WarnEscalation(step.punishment(), Outcome.FAILED, null);
                });
    }

    private CompletableFuture<WarnEscalation> punish(PlayerData player, WarnLadder.Step step, ModerationActor actor, String reason) {
        return switch (step.punishment()) {
            case MUTE -> moderation.mute(() -> player, actor, reason, step.duration()).thenApply(result -> outcome(step, result));
            case BAN -> moderation.ban(() -> player, actor, reason, step.duration(), true).thenApply(result -> outcome(step, result));
        };
    }

    private static WarnEscalation outcome(WarnLadder.Step step, ModerationResult<? extends Punishment> result) {
        return result.getData()
                .map(given -> new WarnEscalation(step.punishment(), Outcome.APPLIED, given.expireDate))
                .orElseGet(() -> new WarnEscalation(step.punishment(), Outcome.FAILED, null));
    }

    /** The punishment the player already has, if the step would not make it longer. */
    private @Nullable Punishment standing(String uuid, WarnLadder.Step step) {
        Punishment current = switch (step.punishment()) {
            case MUTE -> mutes.findByUuid(uuid);
            case BAN -> bans.find(uuid, null);
        };
        if (current == null || current.expired()) return null;
        if (current.expireDate == null) return current;
        return step.duration() != null && !current.expireDate.isBefore(Instant.now().plus(step.duration())) ? current : null;
    }

    private static String reason(IssuedWarn issued) {
        return "Warn W-" + issued.warn().warnId + ", " + issued.activeWarns() + " active: " + issued.warn().reason;
    }
}
