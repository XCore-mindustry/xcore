package org.xcore.protocol.generated.messages.identity;

public enum PlayerPresenceChangedV1State {
    ONLINE("online"),
    MOVED("moved");

    private final String value;

    PlayerPresenceChangedV1State(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static PlayerPresenceChangedV1State fromValue(String value) {
        if (value == null) {
            throw new NullPointerException("value must not be null");
        }
        for (PlayerPresenceChangedV1State candidate : values()) {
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
