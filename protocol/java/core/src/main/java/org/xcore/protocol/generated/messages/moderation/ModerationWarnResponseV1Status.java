package org.xcore.protocol.generated.messages.moderation;

public enum ModerationWarnResponseV1Status {
    WARNED("warned"),
    NOT_FOUND("not_found");

    private final String value;

    ModerationWarnResponseV1Status(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static ModerationWarnResponseV1Status fromValue(String value) {
        if (value == null) {
            throw new NullPointerException("value must not be null");
        }
        for (ModerationWarnResponseV1Status candidate : values()) {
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
