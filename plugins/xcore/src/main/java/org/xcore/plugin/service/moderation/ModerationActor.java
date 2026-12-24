package org.xcore.plugin.service.moderation;

import org.xcore.plugin.permission.Actor;

import java.util.Objects;

/**
 * Represents the administrator or system actor initiating a moderation action.
 * <p>
 * There is no fallback: an action whose initiator is unknown is refused rather than recorded
 * as the console's.
 *
 * @param discordId the moderator's Discord account, or null when there is none
 * @param onDiscord whether they acted from Discord, through the bot, rather than on a server
 */
public record ModerationActor(String name, String discordId, boolean onDiscord) {

    public static final ModerationActor CONSOLE = of(Actor.LocalConsole.AUDIT_NAME, null);

    public ModerationActor {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("A moderation actor needs a name");
        }
        discordId = discordId == null || discordId.isBlank() ? null : discordId;
        if (onDiscord && discordId == null) {
            throw new IllegalArgumentException("A moderation actor on Discord needs a Discord ID");
        }
    }

    public static ModerationActor of(String name, String discordId) {
        return new ModerationActor(name, discordId, false);
    }

    public static ModerationActor of(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        String discordId = actor instanceof Actor.PlayerActor(_, var session) && session != null && session.data != null
                ? session.data.discordId
                : null;
        return of(actor.auditName(), discordId);
    }

    /** Somebody the bot let use one of its commands or buttons. */
    public static ModerationActor onDiscord(String name, String discordId) {
        return new ModerationActor(name, discordId, true);
    }

    /** As {@code admin_discord_id} is stored: empty when there is none. */
    public String storedDiscordId() {
        return discordId == null ? "" : discordId;
    }
}
