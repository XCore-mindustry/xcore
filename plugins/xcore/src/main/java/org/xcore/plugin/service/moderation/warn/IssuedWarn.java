package org.xcore.plugin.service.moderation.warn;

import org.jspecify.annotations.Nullable;
import org.xcore.plugin.model.WarnData;

/**
 * A warn that was given.
 *
 * @param activeWarns how many active warns the player has now
 * @param escalation  what the warn ladder did; null when no step was reached
 * @param auditId     the audit entry; null when it could not be written
 * @param repeated    the request had already been carried out: this is its warn, and nothing was done again
 */
public record IssuedWarn(WarnData warn, int activeWarns, @Nullable WarnEscalation escalation, @Nullable String auditId,
                         boolean repeated) {

    IssuedWarn withEscalation(@Nullable WarnEscalation escalation) {
        return new IssuedWarn(warn, activeWarns, escalation, auditId, repeated);
    }
}
