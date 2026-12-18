package org.xcore.protocol.generated.messages.identity;

public enum PlayerFriendshipChangedV1Change {
    REQUESTED("requested"),
    ACCEPTED("accepted"),
    REMOVED("removed");

    private final String value;

    PlayerFriendshipChangedV1Change(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static PlayerFriendshipChangedV1Change fromValue(String value) {
        if (value == null) {
            throw new NullPointerException("value must not be null");
        }
        for (PlayerFriendshipChangedV1Change candidate : values()) {
            if (candidate.value.equals(value)) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("Unknown enum value: " + value);
    }

    @Override
    public String toString() {
        return value;
    }
}
