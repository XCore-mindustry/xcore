package org.xcore.plugin.service.moderation;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class SanctionNumberTest {

    @ParameterizedTest
    @ValueSource(strings = {"W-12", "w12", "12", " W-12 "})
    void readsANumberWithOrWithoutItsPrefix(String typed) {
        assertThat(SanctionNumber.parse('W', typed)).isEqualTo(12);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "#12", "B-12", "W-0", "W-", "-12", "W-12x", "9999999999"})
    void refusesAnythingElse(String typed) {
        assertThat(SanctionNumber.parse('W', typed)).isNull();
    }
}
