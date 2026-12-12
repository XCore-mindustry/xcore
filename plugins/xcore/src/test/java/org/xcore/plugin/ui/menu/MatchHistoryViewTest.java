package org.xcore.plugin.ui.menu;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.rating.view.MatchPresenters;
import org.xcore.plugin.ui.kit.LayoutAssert;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class MatchHistoryViewTest {
    private static final Instant NOW = Instant.parse("2026-10-09T18:00:00Z");

    @Test
    @DisplayName("times are relative while they are recent and dates after that")
    void when_isRelative() {
        MatchHistoryView view = new MatchHistoryView(new MatchPresenters(), Clock.fixed(NOW, ZoneOffset.UTC));
        var local = LayoutAssert.localization("ru");
        assertThat(view.when(NOW.minusSeconds(20), local)).isEqualTo("только что");
        assertThat(view.when(NOW.minus(Duration.ofMinutes(5)), local)).isEqualTo("5 мин назад");
        assertThat(view.when(NOW.minus(Duration.ofHours(3)), local)).isEqualTo("3 ч назад");
        assertThat(view.when(NOW.minus(Duration.ofHours(30)), local)).isEqualTo("вчера");
        assertThat(view.when(Instant.parse("2026-09-12T10:00:00Z"), local)).isEqualTo("12.09");
        assertThat(view.when(Instant.parse("2025-09-12T10:00:00Z"), local)).isEqualTo("12.09.2025");
    }
}
