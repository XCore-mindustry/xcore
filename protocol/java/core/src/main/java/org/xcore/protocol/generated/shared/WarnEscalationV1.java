package org.xcore.protocol.generated.shared;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.xcore.protocol.generated.runtime.ProtocolPayload;

public record WarnEscalationV1(
        WarnEscalationV1Action action,
        WarnEscalationV1Outcome outcome,
        String expiresAt
) implements ProtocolPayload {
    public WarnEscalationV1 {
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(outcome, "outcome must not be null");
        if (expiresAt != null) {
            Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        }
    }

    @Override
    public Map<String, Object> toPayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (action != null) {
            payload.put("action", action.toString());
        }
        if (outcome != null) {
            payload.put("outcome", outcome.toString());
        }
        if (expiresAt != null) {
            payload.put("expiresAt", expiresAt);
        }
        return payload;
    }
}
