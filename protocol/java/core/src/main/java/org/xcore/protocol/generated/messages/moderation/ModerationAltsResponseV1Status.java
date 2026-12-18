package org.xcore.protocol.generated.messages.moderation;

public enum ModerationAltsResponseV1Status {
    FOUND("found"),
    NOT_FOUND("not_found"),
    DISABLED("disabled");

    private final String value;

    ModerationAltsResponseV1Status(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static ModerationAltsResponseV1Status fromValue(String value) {
        if (value == null) {
            throw new NullPointerException("value must not be null");
        }
        for (ModerationAltsResponseV1Status candidate : values()) {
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
