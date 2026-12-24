package org.xcore.protocol.generated.messages.moderation;

public enum ModerationWarnRevokeResponseV1Status {
    REVOKED("revoked"),
    NOT_FOUND("not_found");

    private final String value;

    ModerationWarnRevokeResponseV1Status(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static ModerationWarnRevokeResponseV1Status fromValue(String value) {
        if (value == null) {
            throw new NullPointerException("value must not be null");
        }
        for (ModerationWarnRevokeResponseV1Status candidate : values()) {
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
