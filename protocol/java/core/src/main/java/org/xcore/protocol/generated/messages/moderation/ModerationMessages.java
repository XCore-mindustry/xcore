package org.xcore.protocol.generated.messages.moderation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.xcore.protocol.generated.runtime.ProtocolPayload;
import org.xcore.protocol.generated.shared.ActorRefV1;
import org.xcore.protocol.generated.shared.AltsAccountV1;
import org.xcore.protocol.generated.shared.AltsLinkV1;
import org.xcore.protocol.generated.shared.ExpirationInfoV1;
import org.xcore.protocol.generated.shared.ModerationTargetRefV1;
import org.xcore.protocol.generated.shared.PlayerCommandTargetV1;
import org.xcore.protocol.generated.shared.PlayerRefV1;
import org.xcore.protocol.generated.shared.VoteKickParticipantV1;
import org.xcore.protocol.generated.shared.WarnEscalationV1;

public final class ModerationMessages {
    private ModerationMessages() {
        throw new AssertionError("No org.xcore.protocol.generated.messages.moderation.ModerationMessages instances");
    }

    public record ModerationAltsRequestV1(
            String server,
            String requestId,
            String target,
            ActorRefV1 actor,
            Integer caseNumber,
            Boolean includeWeak
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.alts.request";
    public static final int MESSAGE_VERSION = 1;

        public ModerationAltsRequestV1 {
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            Objects.requireNonNull(requestId, "requestId must not be null");
            if (requestId.length() < 1) {
                throw new IllegalArgumentException("requestId must be at least 1 characters");
            }
            Objects.requireNonNull(target, "target must not be null");
            if (target.length() < 1) {
                throw new IllegalArgumentException("target must be at least 1 characters");
            }
            Objects.requireNonNull(actor, "actor must not be null");
            if (caseNumber != null) {
                if (caseNumber < 1) {
                    throw new IllegalArgumentException("caseNumber must be >= 1");
                }
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("server", server);
            payload.put("requestId", requestId);
            payload.put("target", target);
            payload.put("actor", actor.toPayload());
            if (caseNumber != null) {
                payload.put("caseNumber", caseNumber);
            }
            if (includeWeak != null) {
                payload.put("includeWeak", includeWeak);
            }
            return payload;
        }
    }

    public record ModerationAltsResponseV1(
            String server,
            String requestId,
            ModerationAltsResponseV1Status status,
            AltsAccountV1 subject,
            List<AltsLinkV1> links,
            Integer sharedIpsSkipped,
            Boolean truncated
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.alts.response";
    public static final int MESSAGE_VERSION = 1;

        public ModerationAltsResponseV1 {
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            Objects.requireNonNull(requestId, "requestId must not be null");
            if (requestId.length() < 1) {
                throw new IllegalArgumentException("requestId must be at least 1 characters");
            }
            Objects.requireNonNull(status, "status must not be null");
            if (subject != null) {
                Objects.requireNonNull(subject, "subject must not be null");
            }
            links = Objects.requireNonNull(links, "links must not be null");
            links = List.copyOf(links);
            for (AltsLinkV1 item : links) {
                Objects.requireNonNull(item, "links[] must not be null");
            }
            if (sharedIpsSkipped != null) {
                if (sharedIpsSkipped < 0) {
                    throw new IllegalArgumentException("sharedIpsSkipped must be >= 0");
                }
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("server", server);
            payload.put("requestId", requestId);
            if (status != null) {
                payload.put("status", status.toString());
            }
            if (subject != null) {
                payload.put("subject", subject.toPayload());
            }
            if (links != null) {
                payload.put(
        "links",
        links.stream()
            .map(item -> item.toPayload())
            .toList()
    );
            }
            if (sharedIpsSkipped != null) {
                payload.put("sharedIpsSkipped", sharedIpsSkipped);
            }
            if (truncated != null) {
                payload.put("truncated", truncated);
            }
            return payload;
        }
    }

    public record ModerationAuditAppendedV1(
            ModerationAuditAppendedV1EntryType entryType,
            ModerationTargetRefV1 target,
            ActorRefV1 actor,
            String reason,
            String server,
            String occurredAt,
            Map<String, Object> details
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.audit.appended";
    public static final int MESSAGE_VERSION = 1;

        public ModerationAuditAppendedV1 {
            Objects.requireNonNull(entryType, "entryType must not be null");
            Objects.requireNonNull(target, "target must not be null");
            Objects.requireNonNull(actor, "actor must not be null");
            Objects.requireNonNull(reason, "reason must not be null");
            if (reason.length() < 1) {
                throw new IllegalArgumentException("reason must be at least 1 characters");
            }
            if (server != null) {
                Objects.requireNonNull(server, "server must not be null");
                if (server.length() < 1) {
                    throw new IllegalArgumentException("server must be at least 1 characters");
                }
            }
            if (occurredAt != null) {
                Objects.requireNonNull(occurredAt, "occurredAt must not be null");
            }
            if (details != null) {
                details = Objects.requireNonNull(details, "details must not be null");
                for (Map.Entry<String, Object> entry : details.entrySet()) {
                    Objects.requireNonNull(entry.getKey(), "details keys must not be null");
                    if (entry.getValue() == null) {
                        continue;
                    }
                    if (!(entry.getValue() instanceof String) && !(entry.getValue() instanceof Number) && !(entry.getValue() instanceof Boolean)) {
                        throw new IllegalArgumentException("details values must be one of: string, number, boolean, null");
                    }
                }
                details = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(details));
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            if (entryType != null) {
                payload.put("entryType", entryType.toString());
            }
            payload.put("target", target.toPayload());
            payload.put("actor", actor.toPayload());
            payload.put("reason", reason);
            if (server != null) {
                payload.put("server", server);
            }
            if (occurredAt != null) {
                payload.put("occurredAt", occurredAt);
            }
            if (details != null) {
                payload.put("details", java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(details)));
            }
            return payload;
        }
    }

    public record ModerationBanCreatedV1(
            PlayerRefV1 target,
            ActorRefV1 actor,
            String reason,
            ExpirationInfoV1 expiration,
            String server,
            String occurredAt,
            Integer banId
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.ban.created";
    public static final int MESSAGE_VERSION = 1;

        public ModerationBanCreatedV1 {
            Objects.requireNonNull(target, "target must not be null");
            Objects.requireNonNull(actor, "actor must not be null");
            Objects.requireNonNull(reason, "reason must not be null");
            if (reason.length() < 1) {
                throw new IllegalArgumentException("reason must be at least 1 characters");
            }
            if (expiration != null) {
                Objects.requireNonNull(expiration, "expiration must not be null");
            }
            if (server != null) {
                Objects.requireNonNull(server, "server must not be null");
                if (server.length() < 1) {
                    throw new IllegalArgumentException("server must be at least 1 characters");
                }
            }
            if (occurredAt != null) {
                Objects.requireNonNull(occurredAt, "occurredAt must not be null");
            }
            if (banId != null) {
                if (banId < 1) {
                    throw new IllegalArgumentException("banId must be >= 1");
                }
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("target", target.toPayload());
            payload.put("actor", actor.toPayload());
            payload.put("reason", reason);
            if (expiration != null) {
                payload.put("expiration", expiration.toPayload());
            }
            if (server != null) {
                payload.put("server", server);
            }
            if (occurredAt != null) {
                payload.put("occurredAt", occurredAt);
            }
            if (banId != null) {
                payload.put("banId", banId);
            }
            return payload;
        }
    }

    public record ModerationKickBannedCommandV1(
            PlayerCommandTargetV1 target,
            String server,
            String requestedAt
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.kick-banned.command";
    public static final int MESSAGE_VERSION = 1;

        public ModerationKickBannedCommandV1 {
            Objects.requireNonNull(target, "target must not be null");
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            if (requestedAt != null) {
                Objects.requireNonNull(requestedAt, "requestedAt must not be null");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("target", target.toPayload());
            payload.put("server", server);
            if (requestedAt != null) {
                payload.put("requestedAt", requestedAt);
            }
            return payload;
        }
    }

    public record ModerationMuteCreatedV1(
            PlayerRefV1 target,
            ActorRefV1 actor,
            String reason,
            ExpirationInfoV1 expiration,
            String server,
            String occurredAt
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.mute.created";
    public static final int MESSAGE_VERSION = 1;

        public ModerationMuteCreatedV1 {
            Objects.requireNonNull(target, "target must not be null");
            Objects.requireNonNull(actor, "actor must not be null");
            Objects.requireNonNull(reason, "reason must not be null");
            if (reason.length() < 1) {
                throw new IllegalArgumentException("reason must be at least 1 characters");
            }
            if (expiration != null) {
                Objects.requireNonNull(expiration, "expiration must not be null");
            }
            if (server != null) {
                Objects.requireNonNull(server, "server must not be null");
                if (server.length() < 1) {
                    throw new IllegalArgumentException("server must be at least 1 characters");
                }
            }
            if (occurredAt != null) {
                Objects.requireNonNull(occurredAt, "occurredAt must not be null");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("target", target.toPayload());
            payload.put("actor", actor.toPayload());
            payload.put("reason", reason);
            if (expiration != null) {
                payload.put("expiration", expiration.toPayload());
            }
            if (server != null) {
                payload.put("server", server);
            }
            if (occurredAt != null) {
                payload.put("occurredAt", occurredAt);
            }
            return payload;
        }
    }

    public record ModerationPardonCommandV1(
            PlayerCommandTargetV1 target,
            String server,
            String requestedAt
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.pardon.command";
    public static final int MESSAGE_VERSION = 1;

        public ModerationPardonCommandV1 {
            Objects.requireNonNull(target, "target must not be null");
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            if (requestedAt != null) {
                Objects.requireNonNull(requestedAt, "requestedAt must not be null");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("target", target.toPayload());
            payload.put("server", server);
            if (requestedAt != null) {
                payload.put("requestedAt", requestedAt);
            }
            return payload;
        }
    }

    public record ModerationVoteKickCreatedV1(
            PlayerRefV1 target,
            ActorRefV1 actor,
            String reason,
            List<VoteKickParticipantV1> votesFor,
            List<VoteKickParticipantV1> votesAgainst,
            Integer rolledBack,
            String server,
            String occurredAt
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.vote-kick.created";
    public static final int MESSAGE_VERSION = 1;

        public ModerationVoteKickCreatedV1 {
            Objects.requireNonNull(target, "target must not be null");
            Objects.requireNonNull(actor, "actor must not be null");
            Objects.requireNonNull(reason, "reason must not be null");
            if (reason.length() < 1) {
                throw new IllegalArgumentException("reason must be at least 1 characters");
            }
            if (votesFor != null) {
                votesFor = Objects.requireNonNull(votesFor, "votesFor must not be null");
                votesFor = List.copyOf(votesFor);
                for (VoteKickParticipantV1 item : votesFor) {
                    Objects.requireNonNull(item, "votesFor[] must not be null");
                }
            }
            if (votesAgainst != null) {
                votesAgainst = Objects.requireNonNull(votesAgainst, "votesAgainst must not be null");
                votesAgainst = List.copyOf(votesAgainst);
                for (VoteKickParticipantV1 item : votesAgainst) {
                    Objects.requireNonNull(item, "votesAgainst[] must not be null");
                }
            }
            if (rolledBack != null) {
                if (rolledBack < 0) {
                    throw new IllegalArgumentException("rolledBack must be >= 0");
                }
            }
            if (server != null) {
                Objects.requireNonNull(server, "server must not be null");
                if (server.length() < 1) {
                    throw new IllegalArgumentException("server must be at least 1 characters");
                }
            }
            if (occurredAt != null) {
                Objects.requireNonNull(occurredAt, "occurredAt must not be null");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("target", target.toPayload());
            payload.put("actor", actor.toPayload());
            payload.put("reason", reason);
            if (votesFor != null) {
                payload.put(
        "votesFor",
        votesFor.stream()
            .map(item -> item.toPayload())
            .toList()
    );
            }
            if (votesAgainst != null) {
                payload.put(
        "votesAgainst",
        votesAgainst.stream()
            .map(item -> item.toPayload())
            .toList()
    );
            }
            if (rolledBack != null) {
                payload.put("rolledBack", rolledBack);
            }
            if (server != null) {
                payload.put("server", server);
            }
            if (occurredAt != null) {
                payload.put("occurredAt", occurredAt);
            }
            return payload;
        }
    }

    public record ModerationWarnCreatedV1(
            int warnId,
            PlayerRefV1 target,
            ActorRefV1 actor,
            String reason,
            ExpirationInfoV1 expiration,
            int activeWarns,
            WarnEscalationV1 escalation,
            Integer caseNumber,
            String server,
            String occurredAt
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.warn.created";
    public static final int MESSAGE_VERSION = 1;

        public ModerationWarnCreatedV1 {
            if (warnId < 1) {
                throw new IllegalArgumentException("warnId must be >= 1");
            }
            Objects.requireNonNull(target, "target must not be null");
            Objects.requireNonNull(actor, "actor must not be null");
            Objects.requireNonNull(reason, "reason must not be null");
            if (reason.length() < 1) {
                throw new IllegalArgumentException("reason must be at least 1 characters");
            }
            Objects.requireNonNull(expiration, "expiration must not be null");
            if (activeWarns < 1) {
                throw new IllegalArgumentException("activeWarns must be >= 1");
            }
            if (escalation != null) {
                Objects.requireNonNull(escalation, "escalation must not be null");
            }
            if (caseNumber != null) {
                if (caseNumber < 1) {
                    throw new IllegalArgumentException("caseNumber must be >= 1");
                }
            }
            if (server != null) {
                Objects.requireNonNull(server, "server must not be null");
                if (server.length() < 1) {
                    throw new IllegalArgumentException("server must be at least 1 characters");
                }
            }
            if (occurredAt != null) {
                Objects.requireNonNull(occurredAt, "occurredAt must not be null");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("warnId", warnId);
            payload.put("target", target.toPayload());
            payload.put("actor", actor.toPayload());
            payload.put("reason", reason);
            payload.put("expiration", expiration.toPayload());
            payload.put("activeWarns", activeWarns);
            if (escalation != null) {
                payload.put("escalation", escalation.toPayload());
            }
            if (caseNumber != null) {
                payload.put("caseNumber", caseNumber);
            }
            if (server != null) {
                payload.put("server", server);
            }
            if (occurredAt != null) {
                payload.put("occurredAt", occurredAt);
            }
            return payload;
        }
    }

    public record ModerationWarnRequestV1(
            String server,
            String requestId,
            String targetUuid,
            ActorRefV1 actor,
            String reason,
            Integer caseNumber,
            String caseActionToken
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.warn.request";
    public static final int MESSAGE_VERSION = 1;

        public ModerationWarnRequestV1 {
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            Objects.requireNonNull(requestId, "requestId must not be null");
            if (requestId.length() < 1) {
                throw new IllegalArgumentException("requestId must be at least 1 characters");
            }
            Objects.requireNonNull(targetUuid, "targetUuid must not be null");
            if (targetUuid.length() < 1) {
                throw new IllegalArgumentException("targetUuid must be at least 1 characters");
            }
            Objects.requireNonNull(actor, "actor must not be null");
            Objects.requireNonNull(reason, "reason must not be null");
            if (reason.length() < 1) {
                throw new IllegalArgumentException("reason must be at least 1 characters");
            }
            if (caseNumber != null) {
                if (caseNumber < 1) {
                    throw new IllegalArgumentException("caseNumber must be >= 1");
                }
            }
            if (caseActionToken != null) {
                Objects.requireNonNull(caseActionToken, "caseActionToken must not be null");
                if (caseActionToken.length() < 1) {
                    throw new IllegalArgumentException("caseActionToken must be at least 1 characters");
                }
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("server", server);
            payload.put("requestId", requestId);
            payload.put("targetUuid", targetUuid);
            payload.put("actor", actor.toPayload());
            payload.put("reason", reason);
            if (caseNumber != null) {
                payload.put("caseNumber", caseNumber);
            }
            if (caseActionToken != null) {
                payload.put("caseActionToken", caseActionToken);
            }
            return payload;
        }
    }

    public record ModerationWarnResponseV1(
            String server,
            String requestId,
            ModerationWarnResponseV1Status status,
            Integer warnId,
            Integer activeWarns,
            String expiresAt,
            WarnEscalationV1 escalation,
            String auditId
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.warn.response";
    public static final int MESSAGE_VERSION = 1;

        public ModerationWarnResponseV1 {
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            Objects.requireNonNull(requestId, "requestId must not be null");
            if (requestId.length() < 1) {
                throw new IllegalArgumentException("requestId must be at least 1 characters");
            }
            Objects.requireNonNull(status, "status must not be null");
            if (warnId != null) {
                if (warnId < 1) {
                    throw new IllegalArgumentException("warnId must be >= 1");
                }
            }
            if (activeWarns != null) {
                if (activeWarns < 0) {
                    throw new IllegalArgumentException("activeWarns must be >= 0");
                }
            }
            if (expiresAt != null) {
                Objects.requireNonNull(expiresAt, "expiresAt must not be null");
            }
            if (escalation != null) {
                Objects.requireNonNull(escalation, "escalation must not be null");
            }
            if (auditId != null) {
                Objects.requireNonNull(auditId, "auditId must not be null");
                if (auditId.length() < 1) {
                    throw new IllegalArgumentException("auditId must be at least 1 characters");
                }
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("server", server);
            payload.put("requestId", requestId);
            if (status != null) {
                payload.put("status", status.toString());
            }
            if (warnId != null) {
                payload.put("warnId", warnId);
            }
            if (activeWarns != null) {
                payload.put("activeWarns", activeWarns);
            }
            if (expiresAt != null) {
                payload.put("expiresAt", expiresAt);
            }
            if (escalation != null) {
                payload.put("escalation", escalation.toPayload());
            }
            if (auditId != null) {
                payload.put("auditId", auditId);
            }
            return payload;
        }
    }

    public record ModerationWarnRevokeRequestV1(
            String server,
            String requestId,
            int warnId,
            ActorRefV1 actor
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.warn.revoke.request";
    public static final int MESSAGE_VERSION = 1;

        public ModerationWarnRevokeRequestV1 {
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            Objects.requireNonNull(requestId, "requestId must not be null");
            if (requestId.length() < 1) {
                throw new IllegalArgumentException("requestId must be at least 1 characters");
            }
            if (warnId < 1) {
                throw new IllegalArgumentException("warnId must be >= 1");
            }
            Objects.requireNonNull(actor, "actor must not be null");
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("server", server);
            payload.put("requestId", requestId);
            payload.put("warnId", warnId);
            payload.put("actor", actor.toPayload());
            return payload;
        }
    }

    public record ModerationWarnRevokeResponseV1(
            String server,
            String requestId,
            ModerationWarnRevokeResponseV1Status status,
            PlayerRefV1 target,
            Integer activeWarns
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "moderation.warn.revoke.response";
    public static final int MESSAGE_VERSION = 1;

        public ModerationWarnRevokeResponseV1 {
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            Objects.requireNonNull(requestId, "requestId must not be null");
            if (requestId.length() < 1) {
                throw new IllegalArgumentException("requestId must be at least 1 characters");
            }
            Objects.requireNonNull(status, "status must not be null");
            if (target != null) {
                Objects.requireNonNull(target, "target must not be null");
            }
            if (activeWarns != null) {
                if (activeWarns < 0) {
                    throw new IllegalArgumentException("activeWarns must be >= 0");
                }
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("server", server);
            payload.put("requestId", requestId);
            if (status != null) {
                payload.put("status", status.toString());
            }
            if (target != null) {
                payload.put("target", target.toPayload());
            }
            if (activeWarns != null) {
                payload.put("activeWarns", activeWarns);
            }
            return payload;
        }
    }
}
