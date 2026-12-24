package org.xcore.plugin.service;

import arc.util.Log;
import com.mongodb.MongoClientException;
import com.mongodb.MongoCommandException;
import com.mongodb.MongoException;
import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoClient;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.database.repository.GameDataRepository;
import org.xcore.plugin.database.repository.MuteDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.database.repository.PunishmentTransfer;
import org.xcore.plugin.database.repository.WarnDataRepository;
import org.xcore.plugin.model.*;
import org.xcore.plugin.permission.grant.GrantStore;
import org.xcore.plugin.rating.ladder.LadderService;
import org.xcore.plugin.service.moderation.AuditService;
import org.xcore.plugin.social.friends.FriendStore;

import java.util.HashMap;
import java.util.Map;

/** Writes both accounts, dependent records and the audit entry in the same Mongo session. */
@Singleton
@RequiredArgsConstructor
class AccountMergeTransaction {
    record Outcome(
            boolean success,
            String errorMessage,
            long gamesTransferred,
            boolean banTransferred,
            boolean muteTransferred
    ) {
        public static Outcome failure(String message) {
            return new Outcome(false, message, 0, false, false);
        }
    }

    private final MongoClient mongoClient;
    private final PlayerDataRepository playerDataRepository;
    private final GameDataRepository gameDataRepository;
    private final BanDataRepository banDataRepository;
    private final MuteDataRepository muteDataRepository;
    private final WarnDataRepository warnDataRepository;
    private final GrantStore grantStore;
    private final FriendStore friendStore;
    private final AuditService auditService;
    private final LadderService ladderService;
    private final TomlXcoreConfig config;

    Outcome execute(AccountMergePlan plan, String reason, AuditActor actor) {
        String oldSourceUuid = plan.sourceBefore().uuid;
        PlayerData targetWorking = plan.targetWorking();
        try (ClientSession session = mongoClient.startSession()) {
            try {
                return session.withTransaction(() -> executeMergeInSession(session, plan, reason, actor));
            } catch (Exception ex) {
                if (ex instanceof MongoException mongo && !config.statistics.enabled && isTransactionUnsupportedException(mongo)) {
                    Log.warn("[AccountMerge] MongoDB transactions unsupported (standalone mode?); falling back to non-transactional merge: @", ex.getMessage());
                    return executeMergeInSession(null, plan, reason, actor);
                }
                PLog.errTag("AccountMerge", "Failed to merge accounts @ -> @. Transaction aborted: @", oldSourceUuid, targetWorking.uuid, ex.getMessage(), ex);
                return Outcome.failure("Transaction aborted: " + ex.getMessage());
            }
        } catch (MongoException ex) {
            if (!config.statistics.enabled && isTransactionUnsupportedException(ex)) {
                Log.warn("[AccountMerge] MongoDB sessions unsupported; falling back to non-transactional merge: @", ex.getMessage());
                return executeMergeInSession(null, plan, reason, actor);
            }
            PLog.errTag("AccountMerge", "Failed to start MongoDB session for @ -> @: @", oldSourceUuid, targetWorking.uuid, ex.getMessage(), ex);
            return Outcome.failure("Failed to start MongoDB session: " + ex.getMessage());
        }
    }

    private Outcome executeMergeInSession(@Nullable ClientSession session, AccountMergePlan plan,
                                          String reason, AuditActor actor) {
        PlayerData sourceBefore = plan.sourceBefore();
        String oldSourceUuid = sourceBefore.uuid;
        PlayerData targetWorking = plan.targetWorking();
        // Without a transaction a refusal after the first write would leave a half-merged account.
        gameDataRepository.checkMerge(session, oldSourceUuid, targetWorking.uuid);

        // 1. Transfer active punishments, as protocol/storage/merges/README.md defines it
        var transfer = new PunishmentTransfer(oldSourceUuid, sourceBefore.pid, targetWorking.uuid,
                PlayerPids.orNull(targetWorking.pid), targetWorking.nickname);
        boolean banTransferred = banDataRepository.transferForMerge(session, transfer);
        boolean muteTransferred = muteDataRepository.transferForMerge(session, transfer);
        long warnsMoved = warnDataRepository.moveForMerge(session, transfer);

        // 2. The old uuid belongs to nobody now: grants left on it in permission_grants would go to
        // whoever connects with it next.
        boolean grantsRevoked = grantStore.revokeAll(session, oldSourceUuid);

        // 2b. Friendships and requests follow the player to the account that survives.
        int friendshipsChanged = friendStore.mergeAccounts(session, oldSourceUuid, targetWorking.uuid);

        // 3. Persist PlayerData
        // Bindings were refreshed before the transaction; a later change still aborts the merge.
        if (!playerDataRepository.saveMergedPlayer(session, sourceBefore, plan.sourceWorking())
                || !playerDataRepository.saveMergedPlayer(session, plan.targetBefore(), targetWorking)) {
            throw new IllegalStateException("Player data changed during merge (Discord link or unlink?); retry the merge.");
        }

        // 4. Reassign matches in games_v2
        long gamesTransferred = (session != null)
                ? gameDataRepository.reassignPlayerMatches(session, oldSourceUuid, targetWorking.uuid)
                : gameDataRepository.reassignPlayerMatches(oldSourceUuid, targetWorking.uuid);

        // 5. Fold ladder standings of every ladder and season into the target account
        int standingsMerged = ladderService.mergePlayer(session, oldSourceUuid, targetWorking.uuid);

        // 6. Record AuditRecord within same transaction boundary
        Map<String, String> auditDetails = new HashMap<>();
        auditDetails.put("source_pid", String.valueOf(sourceBefore.pid));
        auditDetails.put("source_uuid", oldSourceUuid);
        auditDetails.put("source_nickname", sourceBefore.nickname);
        auditDetails.put("target_pid", String.valueOf(targetWorking.pid));
        auditDetails.put("target_uuid", targetWorking.uuid);
        auditDetails.put("target_nickname", targetWorking.nickname);
        auditDetails.put("playtime_added_minutes", String.valueOf(sourceBefore.totalPlayTime));
        auditDetails.put("hexed_points_added", String.valueOf(sourceBefore.hexedPoints));
        auditDetails.put("games_transferred", String.valueOf(gamesTransferred));
        auditDetails.put("standings_merged", String.valueOf(standingsMerged));
        auditDetails.put("ban_transferred", String.valueOf(banTransferred));
        auditDetails.put("mute_transferred", String.valueOf(muteTransferred));
        auditDetails.put("warns_moved", String.valueOf(warnsMoved));
        auditDetails.put("grants_revoked", String.valueOf(grantsRevoked));
        auditDetails.put("friendships_changed", String.valueOf(friendshipsChanged));
        auditDetails.put("atomic_transaction", String.valueOf(session != null));

        AuditAppendCommand appendCommand = AuditAppendCommand.builder()
                .action(AuditAction.MERGE)
                .actor(actor)
                .target(AuditTarget.builder()
                        .uuid(targetWorking.uuid)
                        .pid(targetWorking.pid)
                        .nameSnapshot(targetWorking.nickname)
                        .build())
                .reason(reason != null && !reason.isBlank() ? reason : "Account merge")
                .details(AuditDetails.builder().extra(auditDetails).build())
                .build();

        AuditAppendResult auditResult = (session != null)
                ? auditService.append(session, appendCommand)
                : auditService.append(appendCommand);

        if (auditResult != null && !auditResult.isSuccess()) {
            throw new IllegalStateException("Failed to append audit record: " + auditResult.getMessage().orElse("unknown error"));
        }

        return new Outcome(true, null, gamesTransferred, banTransferred, muteTransferred);
    }

    private boolean isTransactionUnsupportedException(MongoException ex) {
        if (ex instanceof MongoCommandException cmdEx) {
            if (cmdEx.getErrorCode() == 20) {
                return true;
            }
        }
        String msg = ex.getMessage();
        if (msg == null) return false;
        String lower = msg.toLowerCase();
        return lower.contains("standalone")
                || lower.contains("transaction numbers are only allowed on a replica set member or mongos")
                || lower.contains("sessions are not supported")
                || lower.contains("replica set")
                || ex instanceof MongoClientException;
    }
}
