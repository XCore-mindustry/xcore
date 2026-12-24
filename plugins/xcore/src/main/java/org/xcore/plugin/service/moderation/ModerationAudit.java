package org.xcore.plugin.service.moderation;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.config.TomlXcoreConfig;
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
import org.xcore.plugin.permission.Actor;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.network.ModerationProtocolMapper;

import java.time.Duration;
import java.time.Instant;

/** The audit trail of sanctions: who acted, from where, and the event that tells the other services. */
@Singleton
@RequiredArgsConstructor
public class ModerationAudit {
    private static final String UNKNOWN_PLAYER_NAME = "Unknown";

    private final AuditService auditService;
    private final NetworkService network;
    private final TomlXcoreConfig config;

    /**
     * Records a sanction that is already stored. A lost audit row must not undo it, so a failure
     * is logged and returns null. Blocking.
     */
    public @Nullable AuditRecord append(AuditAction action, AuditTarget target, ModerationActor actor,
                                        String reason, AuditDetails details) {
        AuditActor auditActor = actor(actor);
        AuditAppendResult result;
        try {
            result = auditService.append(AuditAppendCommand.builder()
                    .action(action)
                    .target(target)
                    .actor(auditActor)
                    .origin(origin(actor))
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

    /** Publishes {@code moderation.audit.appended} for what {@link #append} returned; nothing for null. */
    public void post(@Nullable AuditRecord record) {
        if (record != null) {
            network.post(ModerationProtocolMapper.toAuditAppended(record, config.server.name));
        }
    }

    /** When the audited sanction happened, for the events about it. */
    public static Instant occurredAt(@Nullable AuditRecord record) {
        return record != null && record.occurredAt != null ? record.occurredAt : Instant.now();
    }

    public static AuditTarget target(String uuid, Integer pid, String name, String ip) {
        return AuditTarget.builder()
                .uuid(uuid == null ? "" : uuid)
                .pid(pid)
                .nameSnapshot(name != null ? name : UNKNOWN_PLAYER_NAME)
                .ipSnapshot(ip)
                .build();
    }

    public static AuditDetails details(Duration duration, Instant expiresAt) {
        return AuditDetails.builder()
                .durationMs(duration == null ? null : duration.toMillis())
                .expiresAt(expiresAt)
                .build();
    }

    private static AuditActor actor(ModerationActor actor) {
        String name = actor.name();
        String discordId = actor.discordId();
        if (actor.onDiscord()) {
            // As the bot writes its own entries, so both find the same person.
            return AuditActor.builder()
                    .type(AuditActorType.DISCORD_USER)
                    .id(discordId)
                    .nameSnapshot(name)
                    .discordId(discordId)
                    .build();
        }
        if (isLocalConsole(name)) {
            return AuditActor.builder()
                    .type(AuditActorType.SERVER_CONSOLE)
                    .id("console")
                    .nameSnapshot("console")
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
                .id(discordId != null ? discordId : name)
                .nameSnapshot(name)
                .discordId(discordId)
                .build();
    }

    private static AuditOrigin origin(ModerationActor actor) {
        AuditOriginChannel channel;
        if (actor.onDiscord()) {
            channel = AuditOriginChannel.DISCORD;
        } else if (isLocalConsole(actor.name()) || isRemoteConsole(actor.name())) {
            channel = AuditOriginChannel.SERVER_CONSOLE;
        } else {
            channel = AuditOriginChannel.IN_GAME;
        }
        return AuditOrigin.builder().channel(channel).source("xcore-plugin").build();
    }

    private static boolean isLocalConsole(String actorName) {
        return "console".equalsIgnoreCase(actorName);
    }

    /** A console command relayed from another server; see {@link Actor.RemoteConsole}. */
    private static boolean isRemoteConsole(String actorName) {
        return actorName.startsWith(Actor.RemoteConsole.AUDIT_PREFIX);
    }
}
