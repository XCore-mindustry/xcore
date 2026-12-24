package org.xcore.protocol.generated.shared;

public enum WarnEscalationV1Action {
    MUTE("mute"),
    BAN("ban");

    private final String value;

    WarnEscalationV1Action(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static WarnEscalationV1Action fromValue(String value) {
        if (value == null) {
            throw new NullPointerException("value must not be null");
        }
        for (WarnEscalationV1Action candidate : values()) {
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
