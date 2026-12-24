package org.xcore.plugin.service.network;

import org.jspecify.annotations.Nullable;
import org.xcore.plugin.model.WarnData;
import org.xcore.plugin.service.moderation.warn.IssuedWarn;
import org.xcore.plugin.service.moderation.warn.RevokedWarn;
import org.xcore.plugin.service.moderation.warn.WarnEscalation;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnCreatedV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnRequestV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnResponseV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnRevokeRequestV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnRevokeResponseV1;
import org.xcore.protocol.generated.messages.moderation.ModerationWarnResponseV1Status;
import org.xcore.protocol.generated.messages.moderation.ModerationWarnRevokeResponseV1Status;
import org.xcore.protocol.generated.shared.WarnEscalationV1;
import org.xcore.protocol.generated.shared.WarnEscalationV1Action;
import org.xcore.protocol.generated.shared.WarnEscalationV1Outcome;

import java.time.Instant;

/** Warns as the {@code moderation.warn.*} messages carry them. */
public final class WarnProtocolMapper {
    private WarnProtocolMapper() {
    }

    public static ModerationWarnCreatedV1 toCreated(IssuedWarn issued, String server) {
        WarnData warn = issued.warn();
        return new ModerationWarnCreatedV1(
                warn.warnId,
                ModerationProtocolMapper.toPlayerRef(warn, warn.pid),
                ModerationProtocolMapper.toActorRef(warn),
                warn.reason,
                ModerationProtocolMapper.toExpirationInfo(warn),
                issued.activeWarns(),
                toEscalation(issued.escalation()),
                warn.caseNumber,
                server,
                Instant.ofEpochMilli(warn.createdModelTime).toString()
        );
    }

    public static ModerationWarnResponseV1 toResponse(ModerationWarnRequestV1 request, IssuedWarn issued) {
        return new ModerationWarnResponseV1(request.server(), request.requestId(), ModerationWarnResponseV1Status.WARNED,
                issued.warn().warnId, issued.activeWarns(), issued.warn().expireDate.toString(),
                toEscalation(issued.escalation()), issued.auditId());
    }

    public static ModerationWarnResponseV1 playerNotFound(ModerationWarnRequestV1 request) {
        return new ModerationWarnResponseV1(request.server(), request.requestId(), ModerationWarnResponseV1Status.NOT_FOUND,
                null, null, null, null, null);
    }

    public static ModerationWarnRevokeResponseV1 toResponse(ModerationWarnRevokeRequestV1 request, RevokedWarn revoked) {
        return new ModerationWarnRevokeResponseV1(request.server(), request.requestId(),
                ModerationWarnRevokeResponseV1Status.REVOKED,
                ModerationProtocolMapper.toPlayerRef(revoked.warn(), revoked.warn().pid), revoked.activeWarns());
    }

    public static ModerationWarnRevokeResponseV1 warnNotFound(ModerationWarnRevokeRequestV1 request) {
        return new ModerationWarnRevokeResponseV1(request.server(), request.requestId(),
                ModerationWarnRevokeResponseV1Status.NOT_FOUND, null, null);
    }

    private static @Nullable WarnEscalationV1 toEscalation(@Nullable WarnEscalation escalation) {
        if (escalation == null) return null;
        var action = switch (escalation.punishment()) {
            case MUTE -> WarnEscalationV1Action.MUTE;
            case BAN -> WarnEscalationV1Action.BAN;
        };
        var outcome = switch (escalation.outcome()) {
            case APPLIED -> WarnEscalationV1Outcome.APPLIED;
            case KEPT -> WarnEscalationV1Outcome.KEPT;
            case FAILED -> WarnEscalationV1Outcome.FAILED;
        };
        return new WarnEscalationV1(action, outcome, escalation.expiresAt() == null ? null : escalation.expiresAt().toString());
    }
}
