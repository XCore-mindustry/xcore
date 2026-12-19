package org.xcore.protocol.generated.shared;

public enum AltsLinkV1Strength {
    DEFINITIVE("definitive"),
    STRONG("strong"),
    MEDIUM("medium"),
    WEAK("weak"),
    HOUSEHOLD("household"),
    CONFIRMED("confirmed");

    private final String value;

    AltsLinkV1Strength(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static AltsLinkV1Strength fromValue(String value) {
        if (value == null) {
            throw new NullPointerException("value must not be null");
        }
        for (AltsLinkV1Strength candidate : values()) {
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
