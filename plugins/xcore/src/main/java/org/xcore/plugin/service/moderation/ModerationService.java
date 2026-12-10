package org.xcore.plugin.service.moderation;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.database.repository.MuteDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.AuditAction;
import org.xcore.plugin.model.AuditActor;
import org.xcore.plugin.model.AuditActorType;
import org.xcore.plugin.model.AuditAppendCommand;
import org.xcore.plugin.model.AuditAppendResult;
import org.xcore.plugin.model.AuditDetails;
import org.xcore.plugin.model.AuditOrigin;
import org.xcore.plugin.model.AuditOriginChannel;
import org.xcore.plugin.model.AuditRecord;
import org.xcore.plugin.model.AuditTarget;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.MuteData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.permission.Actor;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.SecurityService;
import org.xcore.plugin.service.TimeService;
import org.xcore.plugin.service.network.ModerationProtocolMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.regex.Pattern;

import static mindustry.Vars.netServer;

/** Stores sanctions off-thread; callers dispatch their replies through {@link Async#onMain}. */
@Singleton
@RequiredArgsConstructor
public class ModerationService {
    public static final String PLAYER_NOT_FOUND_MESSAGE = "Player not found";
    public static final String BAN_NOT_FOUND_MESSAGE = "Ban not found";
    public static final String BAN_HAS_NO_IP_MESSAGE = "Ban has no IP";
    public static final String BAN_HAS_NO_UUID_MESSAGE = "Ban has no UUID";
    /** {@code details.extra.kind} of the NOTE audit a released ban IP leaves. */
    public static final String BAN_IP_RELEASED_KIND = "ban_ip_released";
    private static final String DEFAULT_REASON = "Not Specified";
    private static final String UNKNOWN_PLAYER_NAME = "Unknown";
    private static final String EMPTY_DISCORD_ID = "";
    private static final String MISSING_IDENTIFIER_MESSAGE = "Either UUID or IP must be provided";
    private static final String BAN_SAVE_FAILED_MESSAGE = "Failed to save ban";
    private static final String BAN_DELETE_FAILED_MESSAGE = "Failed to delete ban";
    private static final String MUTE_SAVE_FAILED_MESSAGE = "Failed to save mute";
    private static final String MUTE_DELETE_FAILED_MESSAGE = "Failed to delete mute";
    private static final String BAN_UPDATE_FAILED_MESSAGE = "Failed to update ban";
    // No "#": in the moderation commands "#123" is a player ID.
    private static final Pattern BAN_ID = Pattern.compile("(?i)(?:b-?)?([1-9][0-9]{0,9})");

    private final PlayerDataRepository playerDataRepository;
    private final BanDataRepository banDataRepository;
    private final MuteDataRepository muteDataRepository;
    private final NetworkService network;
    private final TimeService time;
    private final AuditService auditService;
    private final TomlXcoreConfig config;
    private final Async async;
    private final jakarta.inject.Provider<SecurityService> securityService;

    /**
     * The player a moderation command names: {@code @Steve} by username, {@code #123} or
     * {@code 123} by PID, then by username, then by UUID. Reads the store: storage thread only.
     */
    public PlayerData resolvePlayerData(String target) {
        if (target == null || target.isBlank()) {
            return null;
        }
        target = target.trim();

        if (target.startsWith("@") && target.length() > 1) {
            return playerDataRepository.findByUsername(target.substring(1));
        }

        Integer pid = PlayerPids.parse(target);
        if (pid != null) {
            PlayerData data = playerDataRepository.findByPid(pid);
            if (data != null) return data;
        }

        PlayerData byUsername = playerDataRepository.findByUsername(target);
        if (byUsername != null) {
            return byUsername;
        }

        return playerDataRepository.findByUuid(target);
    }

    /** Bans the player {@code target} finds, by UUID and last IP. */
    public CompletableFuture<ModerationResult<BanData>> ban(Callable<PlayerData> target, ModerationActor actor,
                                                            String reason, Duration duration, boolean kickOnline) {
        return storage(target).thenComposeAsync(player -> {
            if (player == null) {
                return CompletableFuture.completedFuture(ModerationResult.<BanData>failure(PLAYER_NOT_FOUND_MESSAGE));
            }
            // Administration is game-thread state, so the last IP is read here, between the lookup and the write.
            var info = netServer.admins.getInfoOptional(player.uuid);
            String ip = info != null ? info.lastIP : player.ip;
            return storage(() -> saveBan(player.uuid, ip, player.pid, player.nickname, actor, reason, duration, kickOnline));
        }, async::main);
    }

    /** Bans a UUID, an IP or both, which need not belong to a known player; kicks whoever matches. */
    public CompletableFuture<ModerationResult<BanData>> banUuidOrIp(String uuid, String ip, String name, ModerationActor actor,
                                                                    String reason, Duration duration) {
        if (hasNoIdentifier(uuid, ip)) {
            return CompletableFuture.completedFuture(ModerationResult.failure(MISSING_IDENTIFIER_MESSAGE));
        }
        return storage(() -> {
            var known = hasUuid(uuid) ? playerDataRepository.findByUuid(uuid) : null;
            return saveBan(uuid, ip, known != null ? known.pid : null, name, actor, reason, duration, true);
        });
    }

    private ModerationResult<BanData> saveBan(String uuid, String ip, Integer pid, String name, ModerationActor actor,
                                              String reason, Duration duration, boolean kickOnline) {
        Instant expire = toExpireDate(duration);
        String playerName = resolvePlayerName(name);

        if (banDataRepository.isReadOnly()) {
            return ModerationResult.failure(BAN_SAVE_FAILED_MESSAGE);
        }
        BanData ban = BanData.builder()
                .banId(banDataRepository.nextBanId())
                .pid(PlayerPids.orNull(pid))
                .name(playerName)
                .uuid(uuid)
                .ip(ip)
                .adminName(actor.name())
                .adminDiscordId(resolveAdminDiscordId(actor.discordId()))
                .reason(resolveReason(reason))
                .expireDate(expire)
                .build();

        if (!banDataRepository.save(ban)) {
            return ModerationResult.failure(BAN_SAVE_FAILED_MESSAGE);
        }

        AuditRecord audit = appendAudit(AuditAction.BAN, auditTarget(uuid, pid, playerName, ip), actor,
                ban.reason, banAuditDetails(ban, duration, expire));

        if (hasUuid(uuid)) {
            network.post(ModerationProtocolMapper.toBanCreated(ban, config.server.name, eventOccurredAt(audit)));
        }
        postAuditEvent(audit);

        if (kickOnline) {
            network.post(ModerationProtocolMapper.toKickBannedCommand(
                    uuid,
                    pid,
                    playerName,
                    ip,
                    config.server.name,
                    eventOccurredAt(audit)
            ));
        }

        String message = expire != null
                ? "Player '" + playerName + "' banned until " + expire
                : "Player '" + playerName + "' banned successfully";
        return ModerationResult.success(message, ban);
    }

    /** Lifts the ban on the UUID of the player {@code target} finds; a ban of their IP alone stays. */
    public CompletableFuture<ModerationResult<PlayerData>> unban(Callable<PlayerData> target, ModerationActor actor) {
        return forPlayer(target, player -> deleteBan(player.uuid, null, player.pid, player.nickname, actor)
                ? ModerationResult.success("Player '" + player.nickname + "' unbanned successfully", player)
                : ModerationResult.failure(BAN_DELETE_FAILED_MESSAGE));
    }

    /** Lifts the bans on a UUID or an IP. */
    public CompletableFuture<ModerationResult<Void>> unbanUuidOrIp(String uuid, String ip, ModerationActor actor) {
        if (hasNoIdentifier(uuid, ip)) {
            return CompletableFuture.completedFuture(ModerationResult.failure(MISSING_IDENTIFIER_MESSAGE));
        }
        return storage(() -> deleteBan(uuid, ip, null, UNKNOWN_PLAYER_NAME, actor)
                ? ModerationResult.success("Unbanned: UUID=" + uuid + " / IP=" + ip, null)
                : ModerationResult.failure(BAN_DELETE_FAILED_MESSAGE));
    }

    private boolean deleteBan(String uuid, String ip, Integer pid, String name, ModerationActor actor) {
        BanData ban = banDataRepository.find(uuid, ip);
        banDataRepository.assignBanIdIfMissing(ban);
        if (!banDataRepository.delete(uuid, ip)) {
            return false;
        }
        auditAndPublishPardon(AuditAction.UNBAN, uuid, pid != null ? pid : ban != null ? ban.pid : null, name, ip,
                actor, banAuditDetails(ban, null, null));
        return true;
    }

    /** The ban with this number ({@code B-123}), or null. Reads the store: storage thread only. */
    public BanData findBan(int banId) {
        return banDataRepository.findByBanId(banId);
    }

    /**
     * What releasing the IP of a ban did: the ban without its IP, and the other active bans that
     * still hold that IP. While any are left, the address stays banned.
     */
    public record IpRelease(BanData ban, String ip, List<Integer> otherBanIds) {
        public IpRelease {
            // A legacy ban may have no number yet, so the list can hold null: no List.copyOf.
            otherBanIds = Collections.unmodifiableList(new ArrayList<>(otherBanIds));
        }
    }

    /**
     * Lifts the IP part of one active ban and keeps its UUID part: for a player caught by
     * somebody else's ban on a shared address. The banned account stays banned; other bans on
     * the same IP stay too, and the result names them. Leaves a NOTE audit of kind
     * {@value #BAN_IP_RELEASED_KIND}.
     */
    public CompletableFuture<ModerationResult<IpRelease>> releaseBanIp(int banId, ModerationActor actor) {
        return storage(() -> {
            BanData ban = banDataRepository.findByBanId(banId);
            if (ban == null || ban.expired()) {
                return ModerationResult.failure(BAN_NOT_FOUND_MESSAGE);
            }
            String ip = ban.ip;
            if (ip == null || ip.isBlank()) {
                return ModerationResult.failure(BAN_HAS_NO_IP_MESSAGE);
            }
            if (!hasUuid(ban.uuid)) {
                // Without its IP the ban would hold nothing: that is an unban, not a release.
                return ModerationResult.failure(BAN_HAS_NO_UUID_MESSAGE);
            }
            if (!banDataRepository.releaseIp(banId, ip, ban.uuid)) {
                return ModerationResult.failure(BAN_UPDATE_FAILED_MESSAGE);
            }
            ban.ip = null;

            var details = auditDetails(null, null);
            details.extra = Map.of("ban_id", Integer.toString(banId), "kind", BAN_IP_RELEASED_KIND);
            postAuditEvent(appendAudit(AuditAction.NOTE, auditTarget(ban.uuid, ban.pid, ban.name, ip), actor,
                    resolveReason(ban.reason), details));

            // The release is done and audited; the lookup only informs, so it may not fail it.
            List<Integer> others;
            try {
                others = banDataRepository.activeBanIdsWithIp(ip, banId);
            } catch (RuntimeException error) {
                Log.warn("Ban B-@: could not read the other bans on its released IP: @", banId, error.toString());
                others = List.of();
            }
            String message = "Released IP " + ip + " of ban B-" + banId + "; '" + ban.name + "' stays banned by UUID"
                    + (others.isEmpty() ? "" : ". The IP is still banned by " + banList(others));
            return ModerationResult.success(message, new IpRelease(ban, ip, others));
        });
    }

    /** {@code B-72, B-73}; a legacy ban without a number shows as {@code B-?}. */
    public static String banList(List<Integer> banIds) {
        return String.join(", ", banIds.stream().map(id -> "B-" + (id == null ? "?" : id)).toList());
    }

    /** {@code B-123}, {@code b123} or {@code 123} to 123; anything else, {@code #123} included, to null. */
    public static Integer parseBanId(String value) {
        if (value == null) {
            return null;
        }
        var matcher = BAN_ID.matcher(value.trim());
        if (!matcher.matches()) {
            return null;
        }
        long id = Long.parseLong(matcher.group(1));
        return id <= Integer.MAX_VALUE ? (int) id : null;
    }

    private void auditAndPublishPardon(AuditAction action, String uuid, Integer pid, String name, String ip,
                                       ModerationActor actor, AuditDetails details) {
        AuditRecord audit = appendAudit(action, auditTarget(uuid, pid, name, ip), actor, DEFAULT_REASON, details);
        postAuditEvent(audit);
        network.post(ModerationProtocolMapper.toPardonCommand(uuid, pid, name, ip, config.server.name, eventOccurredAt(audit)));
    }

    /** Mutes the player {@code target} finds. */
    public CompletableFuture<ModerationResult<MuteData>> mute(Callable<PlayerData> target, ModerationActor actor,
                                                             String reason, Duration duration) {
        return forPlayer(target, player -> {
            Instant expireDate = toExpireDate(duration);
            MuteData mute = MuteData.builder()
                    .uuid(player.uuid)
                    .pid(PlayerPids.orNull(player.pid))
                    .name(player.nickname)
                    .adminName(actor.name())
                    .adminDiscordId(resolveAdminDiscordId(actor.discordId()))
                    .reason(resolveReason(reason))
                    .expireDate(expireDate)
                    .build();

            if (!muteDataRepository.save(mute)) {
                return ModerationResult.failure(MUTE_SAVE_FAILED_MESSAGE);
            }

            AuditRecord audit = appendAudit(AuditAction.MUTE, auditTarget(player.uuid, player.pid, player.nickname, null),
                    actor, mute.reason, auditDetails(duration, expireDate));

            network.post(ModerationProtocolMapper.toMuteCreated(mute, config.server.name, eventOccurredAt(audit)));
            postAuditEvent(audit);

            securityService.get().setMuted(player.uuid, mute);

            return ModerationResult.success("Player '" + player.nickname + "' muted successfully", mute);
        });
    }

    /** Unmutes the player {@code target} finds. */
    public CompletableFuture<ModerationResult<PlayerData>> unmute(Callable<PlayerData> target, ModerationActor actor) {
        return forPlayer(target, player -> {
            if (!muteDataRepository.delete(player.uuid)) {
                return ModerationResult.failure(MUTE_DELETE_FAILED_MESSAGE);
            }

            auditAndPublishPardon(AuditAction.UNMUTE, player.uuid, player.pid, player.nickname, null, actor, new AuditDetails());

            securityService.get().clearMute(player.uuid);

            return ModerationResult.success("Player '" + player.nickname + "' unmuted successfully", player);
        });
    }

    /** Records a kick the caller has already done; a kick has no stored state besides this row. */
    public void recordKick(String uuid, int pid, String playerName, ModerationActor actor) {
        storage(() -> appendAudit(AuditAction.KICK, auditTarget(uuid, PlayerPids.orNull(pid), playerName, null),
                actor, null, auditDetails(null, null))).exceptionally(error -> {
            Log.err("Kick audit for " + uuid + " failed", error);
            return null;
        });
    }

    public Duration parsePeriod(String periodStr, TimeUnit unit) {
        Instant parsed = time.parsePeriod(periodStr, unit);
        if (parsed == null) {
            return null;
        }
        return Duration.ofMillis(parsed.toEpochMilli());
    }

    /** Runs {@code target}, then {@code action} on the player it found, both on the storage executor. */
    private <T> CompletableFuture<ModerationResult<T>> forPlayer(Callable<PlayerData> target,
                                                                 Function<PlayerData, ModerationResult<T>> action) {
        return storage(() -> {
            PlayerData player = target.call();
            return player == null ? ModerationResult.failure(PLAYER_NOT_FOUND_MESSAGE) : action.apply(player);
        });
    }

    private <T> CompletableFuture<T> storage(Callable<T> task) {
        // Keep persistence, audit, events and the mute cache in the same order across storage threads.
        return async.supply(() -> {
            synchronized (this) {
                return task.call();
            }
        }).future();
    }

    private static String resolveReason(String reason) {
        return (reason != null && !reason.isBlank()) ? reason : DEFAULT_REASON;
    }

    private static String resolvePlayerName(String name) {
        return name != null ? name : UNKNOWN_PLAYER_NAME;
    }

    private static String resolveAdminDiscordId(String adminDiscordId) {
        return adminDiscordId != null ? adminDiscordId : EMPTY_DISCORD_ID;
    }

    private AuditRecord appendAudit(AuditAction action, AuditTarget target, ModerationActor actor,
                                    String reason, AuditDetails details) {
        AuditActor auditActor = auditActor(actor);
        // The sanction is already stored; a lost audit row must not undo it, but must be visible in the log.
        AuditAppendResult result;
        try {
            result = auditService.append(AuditAppendCommand.builder()
                    .action(action)
                    .target(target)
                    .actor(auditActor)
                    .origin(auditOrigin(actor))
                    .reason(reason)
                    .details(details)
                    .build());
        } catch (RuntimeException error) {
            Log.err("Audit @ by @ on @ was not saved", action, auditActor.id, target.uuid);
            Log.err(error);
            return null;
        }
        if (!result.isSuccess()) {
            Log.warn("Audit @ by @ on @ was not saved: @", action, auditActor.id, target.uuid, result.getMessage().orElse(""));
        }
        return result.getRecord().orElse(null);
    }

    private void postAuditEvent(AuditRecord audit) {
        if (audit != null) {
            network.post(ModerationProtocolMapper.toAuditAppended(audit, config.server.name));
        }
    }

    private static Instant eventOccurredAt(AuditRecord audit) {
        return audit != null && audit.occurredAt != null ? audit.occurredAt : Instant.now();
    }

    private static AuditTarget auditTarget(String uuid, Integer pid, String nameSnapshot, String ipSnapshot) {
        return AuditTarget.builder()
                .uuid(uuid == null ? "" : uuid)
                .pid(pid)
                .nameSnapshot(resolvePlayerName(nameSnapshot))
                .ipSnapshot(ipSnapshot)
                .build();
    }

    private static AuditActor auditActor(ModerationActor actor) {
        String name = actor.name();
        String discordId = resolveAdminDiscordId(actor.discordId());
        if ("console".equalsIgnoreCase(name)) {
            return AuditActor.builder()
                    .type(AuditActorType.SERVER_CONSOLE)
                    .id("console")
                    .nameSnapshot("console")
                    .serverId(null)
                    .build();
        }
        if (isRemoteConsole(name)) {
            return AuditActor.builder()
                    .type(AuditActorType.SERVER_CONSOLE)
                    .id(name)
                    .nameSnapshot(name)
                    .serverId(name.substring(Actor.RemoteConsole.AUDIT_PREFIX.length()))
                    .build();
        }

        return AuditActor.builder()
                .type(AuditActorType.PLAYER_ADMIN)
                .id(!discordId.isBlank() ? discordId : name)
                .nameSnapshot(name)
                .discordId(discordId.isBlank() ? null : discordId)
                .build();
    }

    /** A console command relayed from another server; see {@link Actor.RemoteConsole}. */
    private static boolean isRemoteConsole(String actorName) {
        return actorName.startsWith(Actor.RemoteConsole.AUDIT_PREFIX);
    }

    private static AuditOrigin auditOrigin(ModerationActor actor) {
        AuditOriginChannel channel = "console".equalsIgnoreCase(actor.name()) || isRemoteConsole(actor.name())
                ? AuditOriginChannel.SERVER_CONSOLE
                : AuditOriginChannel.IN_GAME;
        return AuditOrigin.builder()
                .channel(channel)
                .source("xcore-plugin")
                .build();
    }

    private static AuditDetails banAuditDetails(BanData ban, Duration duration, Instant expiresAt) {
        var details = auditDetails(duration, expiresAt);
        if (ban != null && ban.banId != null) {
            details.extra = Map.of("ban_id", ban.banId.toString());
        }
        return details;
    }

    private static AuditDetails auditDetails(Duration duration, Instant expiresAt) {
        return AuditDetails.builder()
                .durationMs(duration == null ? null : duration.toMillis())
                .expiresAt(expiresAt)
                .build();
    }

    private static boolean hasNoIdentifier(String uuid, String ip) {
        return uuid == null && ip == null;
    }

    private static boolean hasUuid(String uuid) {
        return uuid != null && !uuid.isBlank();
    }

    private static Instant toExpireDate(Duration duration) {
        return duration != null ? Instant.now().plus(duration) : null;
    }
}
