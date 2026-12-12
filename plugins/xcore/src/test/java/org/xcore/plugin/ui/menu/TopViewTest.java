package org.xcore.plugin.ui.menu;

import mindustry.gen.Iconc;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.integration.top.LeaderboardEntry;
import org.xcore.plugin.ui.kit.LayoutAssert;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TopViewTest {

    @Test
    @DisplayName("formatRankBadge produces correct medal badges")
    void formatRankBadge_medals() {
        assertThat(TopView.formatRankBadge(1)).contains("#1").contains(String.valueOf(Iconc.star));
        assertThat(TopView.formatRankBadge(2)).isEqualTo("[#C0C0C0]#2[]");
        assertThat(TopView.formatRankBadge(3)).isEqualTo("[#D99058]#3[]");
        assertThat(TopView.formatRankBadge(4)).isEqualTo("[gray]#4[]");
        assertThat(TopView.formatRankBadge(10)).isEqualTo("[gray]#10[]");
    }

    @Test
    @DisplayName("resolveNickname preserves valid hex colors and handles empty nicknames and truncation")
    void resolveNickname_handlesColorsAndLimits() {
        LeaderboardEntry normal = new LeaderboardEntry("u1", 5, "NormalPlayer", "1000", Map.of(), "");
        assertThat(TopView.resolveNickname(normal, Map.of(), 24, LayoutAssert.localization("en"))).isEqualTo("NormalPlayer");

        LeaderboardEntry withGlyphAndColor = new LeaderboardEntry("u2", 58, " [#FFFFFFFF]TR|@XDictator", "1000", Map.of(), "");
        // Should keep colors intact, never escaping to [[#FFFFFFFF]
        String resolved = TopView.resolveNickname(withGlyphAndColor, Map.of(), 24, LayoutAssert.localization("en"));
        assertThat(resolved).contains("[#FFFFFFFF]");
        assertThat(resolved).doesNotContain("[[");

        // Empty nickname falls back to Player #rank
        LeaderboardEntry empty = new LeaderboardEntry("u3", 55, "   ", "1000", Map.of(), "");
        assertThat(TopView.resolveNickname(empty, Map.of(), 24, LayoutAssert.localization("en"))).isEqualTo("Player #55");

        // Stripped whitespace / color-only nickname falls back to Player #rank
        LeaderboardEntry colorOnly = new LeaderboardEntry("u4", 77, "[#123456]   []", "1000", Map.of(), "");
        assertThat(TopView.resolveNickname(colorOnly, Map.of(), 24, LayoutAssert.localization("en"))).isEqualTo("Player #77");

        // Nickname exceeding maxPlainLen truncates cleanly on visible plain text
        LeaderboardEntry longNick = new LeaderboardEntry("u5", 10, "VeryLongNicknameExceedingLimitHere", "1000", Map.of(), "");
        String truncated = TopView.resolveNickname(longNick, Map.of(), 10, LayoutAssert.localization("en"));
        assertThat(truncated).isEqualTo("VeryLongNi...");
    }
}
