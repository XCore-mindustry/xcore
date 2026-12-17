package org.xcore.plugin.social.presence;

import java.util.Locale;

/** What a player's friends see of them while they play. */
public enum Visibility {
    /** Online, and on which server: friends can join them. */
    SERVER("server"),
    /** Online, but not where. */
    ONLINE("online"),
    /** Offline to everyone. */
    HIDDEN("hidden");

    private final String id;

    Visibility(String id) {
        this.id = id;
    }

    /** The value stored in {@code players.friend_visibility} and in Redis. */
    public String id() {
        return id;
    }

    /** An unknown or missing value reads as the default, {@link #SERVER}. */
    public static Visibility parse(String id) {
        if (id != null) {
            String normalized = id.trim().toLowerCase(Locale.ROOT);
            for (Visibility visibility : values()) {
                if (visibility.id.equals(normalized)) return visibility;
            }
        }
        return SERVER;
    }

    /** The next value, for a settings button that cycles through them. */
    public Visibility next() {
        return values()[(ordinal() + 1) % values().length];
    }
}
