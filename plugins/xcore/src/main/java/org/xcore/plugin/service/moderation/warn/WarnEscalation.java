package org.xcore.plugin.service.moderation.warn;

import org.jspecify.annotations.Nullable;

import java.time.Instant;

/**
 * What the warn ladder did after a warn.
 *
 * @param expiresAt when the punishment ends; null when it is permanent or was not given
 */
public record WarnEscalation(WarnLadder.Punishment punishment, Outcome outcome, @Nullable Instant expiresAt) {
    public enum Outcome {
        /** The punishment was given. */
        APPLIED,
        /** The player already has the same punishment for at least as long; it stands. */
        KEPT,
        /** The warn is stored, the punishment is not: staff have to give it by hand. */
        FAILED
    }
}
