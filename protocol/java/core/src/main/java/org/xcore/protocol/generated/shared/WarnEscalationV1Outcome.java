package org.xcore.protocol.generated.shared;

public enum WarnEscalationV1Outcome {
    APPLIED("applied"),
    KEPT("kept"),
    FAILED("failed");

    private final String value;

    WarnEscalationV1Outcome(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static WarnEscalationV1Outcome fromValue(String value) {
        if (value == null) {
            throw new NullPointerException("value must not be null");
        }
        for (WarnEscalationV1Outcome candidate : values()) {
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
