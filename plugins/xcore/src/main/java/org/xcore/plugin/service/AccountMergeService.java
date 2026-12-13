package org.xcore.plugin.service;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.*;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Administrative utility service for merging a source player account into a target player account.
 * Consolidates playtime, ratings, points, badges, linkage, and match history.
 * Performs atomic multi-entity merging via MongoDB ClientSession transactions when available,
 * falling back cleanly to non-transactional mode for standalone MongoDB instances.
 * Intended ONLY for Server Console and Discord Bot administration.
 */
@Singleton
@RequiredArgsConstructor
public class AccountMergeService {

    public record MergeRequest(
            String sourceIdentifier,
            String targetIdentifier,
            String reason,
            AuditActor actor
    ) {}

    public record MergeResult(
            boolean success,
            String message,
            PlayerData sourceBefore,
            PlayerData targetBefore,
            PlayerData targetAfter,
            long gamesTransferred,
            boolean banTransferred,
            boolean muteTransferred
    ) {
        public static MergeResult failure(String message) {
            return new MergeResult(false, message, null, null, null, 0, false, false);
        }
    }

    private final PlayerDataRepository playerDataRepository;
    private final FindService findService;
    private final AccountMergeTransaction transaction;
    private final AccountMergeRefresh refresh;

    public CompletableFuture<MergeResult> mergeAsync(MergeRequest request) {
        return CompletableFuture.supplyAsync(() -> merge(request));
    }

    public CompletableFuture<MergeResult> mergeAccountsAsync(String sourceUuid, String targetUuid) {
        return CompletableFuture.supplyAsync(() -> mergeAccounts(sourceUuid, targetUuid));
    }

    public MergeResult mergeAccounts(String sourceUuid, String targetUuid) {
        return merge(new MergeRequest(sourceUuid, targetUuid, "Account merge", console()));
    }

    private static AuditActor console() {
        return AuditActor.builder()
                .type(AuditActorType.SERVER_CONSOLE)
                .nameSnapshot("Console")
                .id("console")
                .build();
    }

    public MergeResult merge(MergeRequest request) {
        if (request == null) {
            return MergeResult.failure("Merge request cannot be null");
        }
        if (request.sourceIdentifier() == null || request.sourceIdentifier().isBlank()) {
            return MergeResult.failure("Source identifier cannot be empty");
        }
        if (request.targetIdentifier() == null || request.targetIdentifier().isBlank()) {
            return MergeResult.failure("Target identifier cannot be empty");
        }

        PlayerData source = findService.playerData(request.sourceIdentifier().trim());
        if (source == null) {
            return MergeResult.failure("Source player not found: " + request.sourceIdentifier());
        }

        PlayerData target = findService.playerData(request.targetIdentifier().trim());
        if (target == null) {
            return MergeResult.failure("Target player not found: " + request.targetIdentifier());
        }

        if (source.pid == target.pid || Objects.equals(source.uuid, target.uuid)) {
            return MergeResult.failure("Cannot merge account into itself (PID #" + source.pid + ")");
        }

        if (source.uuid != null && source.uuid.startsWith("merged:")) {
            return MergeResult.failure("Source player #" + source.pid + " was already merged into another account.");
        }
        // A closed account would take the source's games under its merged: UUID, out of every profile.
        if (target.uuid != null && target.uuid.startsWith("merged:")) {
            return MergeResult.failure("Target player #" + target.pid + " was merged into another account and is closed.");
        }

        // Only the binding comes from Mongo; keep unsaved progress from the session cache.
        PlayerData sourceBinding = playerDataRepository.findByUuid(source.uuid);
        PlayerData targetBinding = playerDataRepository.findByUuid(target.uuid);
        if (sourceBinding == null || targetBinding == null) {
            return MergeResult.failure("Player data changed before merge; retry the merge.");
        }
        var plan = AccountMergePlan.prepare(source, target, sourceBinding, targetBinding);
        AccountMergeTransaction.Outcome outcome;
        try {
            outcome = transaction.execute(plan, request.reason(), request.actor() != null ? request.actor() : console());
        } catch (IllegalStateException e) {
            // The non-transactional fallback refuses by throwing, like the transaction does inside withTransaction.
            return MergeResult.failure(e.getMessage());
        }
        if (!outcome.success()) {
            return MergeResult.failure(outcome.errorMessage());
        }

        refresh.afterMerge(source, target, plan);
        PlayerData sourceBefore = plan.sourceBefore();
        PlayerData targetWorking = plan.targetWorking();
        String successMsg = String.format("Successfully merged player #%d (%s) into #%d (%s). Transferred: %d min playtime, %d matches.",
                sourceBefore.pid, sourceBefore.nickname, targetWorking.pid, targetWorking.nickname, sourceBefore.totalPlayTime, outcome.gamesTransferred());

        return new MergeResult(true, successMsg, sourceBefore, plan.targetBefore(), plan.targetSnapshot(),
                outcome.gamesTransferred(), outcome.banTransferred(), outcome.muteTransferred());
    }
}
