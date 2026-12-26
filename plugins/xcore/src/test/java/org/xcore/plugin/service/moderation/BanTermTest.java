package org.xcore.plugin.service.moderation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.xcore.plugin.service.TimeService;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class BanTermTest {
    private final TimeService time = new TimeService();

    @ParameterizedTest
    @CsvSource({"1d,PT24H", "12h,PT12H", "1d12h,PT36H", "30,PT720H", "1000d,PT24000H", "1000,PT24000H", "2y,PT17520H", "' 1D ',PT24H"})
    void aTermIsReadInDaysUpToTheLimit(String text, Duration expected) {
        assertThat(BanTerm.parse(text, time)).isEqualTo(new BanTerm(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {"perm", "PERM", " permanent "})
    void permHasNoDuration(String text) {
        assertThat(BanTerm.parse(text, time)).isEqualTo(BanTerm.PERMANENT);
        assertThat(BanTerm.PERMANENT.permanent()).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "forever", "0", "0d", "-1d", "1001", "1001d", "1000d1s", "3y", "9999y",
            "2147483647y", "9999999999d", "9999999999", "1mo", "1.5d", "perm1d", "1dd", "1d2", "1h 30m"})
    void anythingElseIsRefused(String text) {
        assertThat(BanTerm.parse(text, time)).isNull();
    }

    @Test
    void aHugeTextFromAPacketIsRefusedToo() {
        assertThat(BanTerm.parse("1s".repeat(20_000), time)).isNull();
    }
}
