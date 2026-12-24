package org.xcore.plugin.service.moderation.warn;

import org.jspecify.annotations.Nullable;
import org.xcore.plugin.service.moderation.ModerationActor;

/**
 * Who warns and why.
 *
 * @param requestId       names a request that may be repeated, so it gives one warn; null for a command
 * @param caseNumber      the Discord case the warn comes from
 * @param caseActionToken lets the bot find the audit entry of a case action it did not see finish
 */
public record WarnOrder(ModerationActor actor, String reason, @Nullable String requestId, @Nullable Integer caseNumber,
                        @Nullable String caseActionToken) {

    /** A warn from a command in game or in a console. */
    public static WarnOrder command(ModerationActor actor, String reason) {
        return new WarnOrder(actor, reason, null, null, null);
    }
}
