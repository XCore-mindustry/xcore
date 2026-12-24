package org.xcore.plugin.service.moderation.warn;

import org.xcore.plugin.model.WarnData;

/** A warn that was taken back, and how many active ones the player has left. */
public record RevokedWarn(WarnData warn, int activeWarns) {
}
