package org.xcore.plugin.social.friends;

import java.util.Locale;

/** Which friend notices a player gets in chat. */
public enum Notices {
    /** Friends coming online or leaving for another server, requests and invites. */
    ALL("all"),
    /** Only what asks for an answer: requests and invites. */
    INVITES("invites"),
    /** None; the friends menu still shows everything. */
    OFF("off");

    private final String id;

    Notices(String id) {
        this.id = id;
    }

    /** The value stored in {@code players.friend_notices}. */
    public String id() {
        return id;
    }

    public static Notices parse(String id) {
        if (id != null) {
            String normalized = id.trim().toLowerCase(Locale.ROOT);
            for (Notices notices : values()) {
                if (notices.id.equals(normalized)) return notices;
            }
        }
        return ALL;
    }

    public boolean presence() {
        return this == ALL;
    }

    public boolean requests() {
        return this != OFF;
    }
}
