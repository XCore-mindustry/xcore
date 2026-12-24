package org.xcore.plugin.service.moderation.warn;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.WarnDataRepository;
import org.xcore.plugin.model.AuditAction;
import org.xcore.plugin.model.AuditDetails;
import org.xcore.plugin.model.AuditRecord;
import org.xcore.plugin.model.AuditTarget;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.model.WarnData;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.service.moderation.ModerationAudit;
import org.xcore.plugin.service.moderation.ModerationResult;
import org.xcore.plugin.service.moderation.ModerationService;
import org.xcore.plugin.service.moderation.SanctionNumber;
import org.xcore.plugin.service.network.WarnProtocolMapper;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;

/**
 * Gives and takes back warns, for the in-game and console commands and for the bot. The only place
 * that does, so a warn always leaves the same audit entry, event, punishment and notice.
 * The design is in docs/architecture/warns-design-spec.md.
 */
@Singleton
@RequiredArgsConstructor
public class WarnService {
    public static final String WARN_NOT_FOUND_MESSAGE = "Warn not found";
    /**
     * {@code details.extra.kind} of the NOTE audit a warn that was taken back leaves. Not an action
     * of its own: servers on an older jar could not read an audit row with an unknown action.
     */
    public static final String WARN_REVOKED_KIND = "warn_revoked";
    private static final String READ_ONLY_MESSAGE = "The database is read-only";

    private final WarnDataRepository warns;
    private final WarnLadder ladder;
    private final WarnEscalator escalator;
    private final WarnNotifier notifier;
    private final ModerationAudit audit;
    private final NetworkService network;
    private final TomlXcoreConfig config;
    private final Async async;

    /**
     * Warns the player {@code target} finds, punishes them if the warn ladder says so, and tells
     * them and the other services. {@code target} runs off the game thread.
     */
    public CompletableFuture<ModerationResult<IssuedWarn>> warn(Callable<PlayerData> target, WarnOrder order) {
        return async.supply(() -> {
            PlayerData player = target.call();
            return player == null ? null : new Stored(player, store(player, order));
        }).future().thenCompose(stored -> {
            if (stored == null) return failed(ModerationService.PLAYER_NOT_FOUND_MESSAGE);
            if (stored.issued() == null) return failed(READ_ONLY_MESSAGE);
            if (stored.issued().repeated()) return CompletableFuture.completedFuture(ModerationResult.success(stored.issued()));
            return escalator.escalate(stored.player(), stored.issued(), order.actor())
                    .thenApply(escalation -> announce(stored.issued().withEscalation(escalation)));
        });
    }

    /** Takes back an active warn. A punishment it led to stays: that is a mute or a ban to lift. */
    public CompletableFuture<ModerationResult<RevokedWarn>> revoke(int warnId, ModerationActor actor) {
        return async.supply(() -> {
            WarnData warn = warns.deleteActive(warnId);
            if (warn == null) return ModerationResult.<RevokedWarn>failure(WARN_NOT_FOUND_MESSAGE);

            var details = ModerationAudit.details(null, null);
            details.extra = Map.of("kind", WARN_REVOKED_KIND, "warn_id", Integer.toString(warnId));
            audit.post(audit.append(AuditAction.NOTE, auditTarget(warn), actor, warn.reason, details));
            return ModerationResult.success(new RevokedWarn(warn, warns.activeOf(warn.uuid).size()));
        }).future();
    }

    /** The active warn with this number, or null. Reads the store: storage thread only. */
    public @Nullable WarnData find(int warnId) {
        return warns.findActive(warnId);
    }

    /** The player's active warns, oldest first. */
    public CompletableFuture<List<WarnData>> active(String uuid) {
        return async.supply(() -> warns.activeOf(uuid)).future();
    }

    /** {@code W-12}, {@code w12} or {@code 12} to 12; anything else, {@code #12} included, to null. */
    public static @Nullable Integer parseWarnId(String value) {
        return SanctionNumber.parse('W', value);
    }

    /** @param issued null when the database is read-only */
    private record Stored(PlayerData player, @Nullable IssuedWarn issued) {
    }

    /** Storage thread. */
    private @Nullable IssuedWarn store(PlayerData player, WarnOrder order) {
        if (warns.isReadOnly()) return null;
        WarnData draft = WarnData.builder()
                .uuid(player.uuid)
                .pid(PlayerPids.orNull(player.pid))
                .name(player.nickname)
                .adminName(order.actor().name())
                .adminDiscordId(order.actor().storedDiscordId())
                .reason(order.reason())
                .expireDate(Instant.now().plus(ladder.activeFor()))
                .caseNumber(order.caseNumber())
                .requestId(order.requestId())
                .build();
        int before = countActive(player.uuid);
        WarnData warn = warns.insertOnce(draft);
        if (warn != draft) return new IssuedWarn(warn, countActive(warn.uuid), null, null, true);

        int active = countActiveAfter(warn, before);

        AuditRecord record = audit.append(AuditAction.WARN, auditTarget(warn), order.actor(), warn.reason,
                auditDetails(warn, active, order.caseActionToken()));
        audit.post(record);
        return new IssuedWarn(warn, active, null, record == null ? null : record.auditId, false);
    }

    private int countActive(String uuid) {
        return warns.activeOf(uuid).size();
    }

    /**
     * Counts again, to include a warn given at the same moment. From here the warn is stored, so a
     * failure must not pass for "not warned": the moderator would warn again.
     */
    private int countActiveAfter(WarnData warn, int before) {
        try {
            return countActive(warn.uuid);
        } catch (RuntimeException error) {
            PLog.err("Could not count the active warns after warn " + warn.warnId, error);
            return before + 1;
        }
    }

    private ModerationResult<IssuedWarn> announce(IssuedWarn issued) {
        network.post(WarnProtocolMapper.toCreated(issued, config.server.name));
        notifier.show(issued.warn().uuid);
        return ModerationResult.success(issued);
    }

    private AuditDetails auditDetails(WarnData warn, int active, @Nullable String caseActionToken) {
        var details = ModerationAudit.details(ladder.activeFor(), warn.expireDate);
        var extra = new HashMap<String, String>();
        extra.put("warn_id", warn.warnId.toString());
        extra.put("active_warns", Integer.toString(active));
        if (warn.caseNumber != null) extra.put("case", warn.caseNumber.toString());
        if (caseActionToken != null) extra.put("case_action_token", caseActionToken);
        details.extra = extra;
        return details;
    }

    private static AuditTarget auditTarget(WarnData warn) {
        return ModerationAudit.target(warn.uuid, warn.pid, warn.name, null);
    }

    private static CompletableFuture<ModerationResult<IssuedWarn>> failed(String message) {
        return CompletableFuture.completedFuture(ModerationResult.failure(message));
    }
}
