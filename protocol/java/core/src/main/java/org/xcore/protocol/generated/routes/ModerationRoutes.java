package org.xcore.protocol.generated.routes;

import static java.util.Map.entry;

import java.util.Map;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages;

public final class ModerationRoutes {
    private ModerationRoutes() {
        throw new AssertionError("No org.xcore.protocol.generated.routes.ModerationRoutes instances");
    }

    public record MessageKey(String messageType, int messageVersion) {}

    public record RouteResponseDescriptor(
            String messageType,
            int messageVersion,
            Class<?> payloadType,
            String stream,
            Map<String, String> bindings
    ) {}

    public record RouteDescriptor(
            String family,
            String methodName,
            String messageType,
            int messageVersion,
            Class<?> payloadType,
            String kind,
            String stream,
            Map<String, String> bindings,
            String targetScope,
            int ttlMs,
            boolean replayable,
            boolean idempotentConsumerRecommended,
            String owner,
            RouteResponseDescriptor response
    ) {}

    public static final RouteDescriptor MODERATION_BAN_CREATED_V1 = new RouteDescriptor(
            "moderation",
            "moderationBanCreatedV1Route",
            "moderation.ban.created",
            1,
            ModerationMessages.ModerationBanCreatedV1.class,
            "event",
            "xcore:evt:moderation:ban",
            Map.of(),
            "broadcast",
            120000,
            true,
            true,
            "moderation",
            null
    );

    public static final RouteDescriptor MODERATION_MUTE_CREATED_V1 = new RouteDescriptor(
            "moderation",
            "moderationMuteCreatedV1Route",
            "moderation.mute.created",
            1,
            ModerationMessages.ModerationMuteCreatedV1.class,
            "event",
            "xcore:evt:moderation:mute",
            Map.of(),
            "broadcast",
            120000,
            true,
            true,
            "moderation",
            null
    );

    public static final RouteDescriptor MODERATION_VOTE_KICK_CREATED_V1 = new RouteDescriptor(
            "moderation",
            "moderationVoteKickCreatedV1Route",
            "moderation.vote-kick.created",
            1,
            ModerationMessages.ModerationVoteKickCreatedV1.class,
            "event",
            "xcore:evt:moderation:votekick",
            Map.of(),
            "broadcast",
            120000,
            true,
            true,
            "moderation",
            null
    );

    public static final RouteDescriptor MODERATION_KICK_BANNED_COMMAND_V1 = new RouteDescriptor(
            "moderation",
            "moderationKickBannedCommandV1Route",
            "moderation.kick-banned.command",
            1,
            ModerationMessages.ModerationKickBannedCommandV1.class,
            "command",
            "xcore:cmd:kick-banned:{server}",
            Map.of("server", "payload.server"),
            "server",
            120000,
            false,
            true,
            "moderation",
            null
    );

    public static final RouteDescriptor MODERATION_PARDON_COMMAND_V1 = new RouteDescriptor(
            "moderation",
            "moderationPardonCommandV1Route",
            "moderation.pardon.command",
            1,
            ModerationMessages.ModerationPardonCommandV1.class,
            "command",
            "xcore:cmd:pardon-player:{server}",
            Map.of("server", "payload.server"),
            "server",
            120000,
            false,
            true,
            "moderation",
            null
    );

    public static final RouteDescriptor MODERATION_AUDIT_APPENDED_V1 = new RouteDescriptor(
            "moderation",
            "moderationAuditAppendedV1Route",
            "moderation.audit.appended",
            1,
            ModerationMessages.ModerationAuditAppendedV1.class,
            "event",
            "xcore:evt:moderation:audit",
            Map.of(),
            "broadcast",
            120000,
            true,
            true,
            "moderation",
            null
    );

    public static final RouteDescriptor MODERATION_ALTS_REQUEST_V1 = new RouteDescriptor(
            "moderation",
            "moderationAltsRequestV1Route",
            "moderation.alts.request",
            1,
            ModerationMessages.ModerationAltsRequestV1.class,
            "rpc-request",
            "xcore:rpc:req:{server}",
            Map.of("server", "payload.server"),
            "server",
            10000,
            false,
            true,
            "moderation",
            new RouteResponseDescriptor(
                    "moderation.alts.response",
                    1,
                    ModerationMessages.ModerationAltsResponseV1.class,
                    "xcore:rpc:resp:{requester}",
                    Map.of("requester", "rpc.requester")
            )
    );

    public static final RouteDescriptor MODERATION_WARN_CREATED_V1 = new RouteDescriptor(
            "moderation",
            "moderationWarnCreatedV1Route",
            "moderation.warn.created",
            1,
            ModerationMessages.ModerationWarnCreatedV1.class,
            "event",
            "xcore:evt:moderation:warn",
            Map.of(),
            "broadcast",
            120000,
            true,
            true,
            "moderation",
            null
    );

    public static final RouteDescriptor MODERATION_WARN_REQUEST_V1 = new RouteDescriptor(
            "moderation",
            "moderationWarnRequestV1Route",
            "moderation.warn.request",
            1,
            ModerationMessages.ModerationWarnRequestV1.class,
            "rpc-request",
            "xcore:rpc:req:{server}",
            Map.of("server", "payload.server"),
            "server",
            10000,
            false,
            true,
            "moderation",
            new RouteResponseDescriptor(
                    "moderation.warn.response",
                    1,
                    ModerationMessages.ModerationWarnResponseV1.class,
                    "xcore:rpc:resp:{requester}",
                    Map.of("requester", "rpc.requester")
            )
    );

    public static final RouteDescriptor MODERATION_WARN_REVOKE_REQUEST_V1 = new RouteDescriptor(
            "moderation",
            "moderationWarnRevokeRequestV1Route",
            "moderation.warn.revoke.request",
            1,
            ModerationMessages.ModerationWarnRevokeRequestV1.class,
            "rpc-request",
            "xcore:rpc:req:{server}",
            Map.of("server", "payload.server"),
            "server",
            10000,
            false,
            true,
            "moderation",
            new RouteResponseDescriptor(
                    "moderation.warn.revoke.response",
                    1,
                    ModerationMessages.ModerationWarnRevokeResponseV1.class,
                    "xcore:rpc:resp:{requester}",
                    Map.of("requester", "rpc.requester")
            )
    );

    public static final Map<MessageKey, RouteDescriptor> ROUTES_BY_MESSAGE = Map.ofEntries(
            entry(key("moderation.ban.created", 1), MODERATION_BAN_CREATED_V1),
            entry(key("moderation.mute.created", 1), MODERATION_MUTE_CREATED_V1),
            entry(key("moderation.vote-kick.created", 1), MODERATION_VOTE_KICK_CREATED_V1),
            entry(key("moderation.kick-banned.command", 1), MODERATION_KICK_BANNED_COMMAND_V1),
            entry(key("moderation.pardon.command", 1), MODERATION_PARDON_COMMAND_V1),
            entry(key("moderation.audit.appended", 1), MODERATION_AUDIT_APPENDED_V1),
            entry(key("moderation.alts.request", 1), MODERATION_ALTS_REQUEST_V1),
            entry(key("moderation.warn.created", 1), MODERATION_WARN_CREATED_V1),
            entry(key("moderation.warn.request", 1), MODERATION_WARN_REQUEST_V1),
            entry(key("moderation.warn.revoke.request", 1), MODERATION_WARN_REVOKE_REQUEST_V1)
    );

    private static MessageKey key(String messageType, int messageVersion) {
        return new MessageKey(messageType, messageVersion);
    }
}
