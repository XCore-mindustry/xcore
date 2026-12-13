package org.xcore.plugin.ui.menu;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.ui.kit.TextWidth;

import static org.assertj.core.api.Assertions.assertThat;

class AuditHistoryViewTest {
    private static final String LONG_ID = "0193a7c4-5b2e-7d10-9f3a-6c1e8b4d2f70";

    @Test
    @DisplayName("an id is cut into lines, each of which fits")
    void lines_cutAnIdToTheWidth() {
        String cut = AuditHistoryView.lines(LONG_ID, 200f);

        assertThat(cut.replace("\n", "")).isEqualTo(LONG_ID);
        assertThat(cut.split("\n")).hasSizeGreaterThan(1).allMatch(line -> TextWidth.of(line) <= 200f);
        assertThat(AuditHistoryView.lines("short", 200f)).isEqualTo("short");
    }
}
