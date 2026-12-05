package org.xcore.protocol.generated.messages.cases;

public enum CasesApplicationSubmittedV1Locale {
    EN("en"),
    RU("ru"),
    UK("uk");

    private final String value;

    CasesApplicationSubmittedV1Locale(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static CasesApplicationSubmittedV1Locale fromValue(String value) {
        if (value == null) {
            throw new NullPointerException("value must not be null");
        }
        for (CasesApplicationSubmittedV1Locale candidate : values()) {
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
