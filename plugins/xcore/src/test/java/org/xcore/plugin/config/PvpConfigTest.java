package org.xcore.plugin.config;

import arc.files.Fi;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PvpConfigTest {

    @Test
    @DisplayName("an excluded map matches whatever its case and colours")
    void excludedMapIgnoresCaseAndColours() {
        PvpConfig.BalanceConfig balance = new PvpConfig.BalanceConfig();
        balance.excludedMaps = List.of("Island Duel");

        assertThat(balance.excludes("[red]island duel ")).isTrue();
        assertThat(balance.excludes("Glacier")).isFalse();
        assertThat(balance.excludes(null)).isFalse();
    }

    @Test
    @DisplayName("out-of-range numbers fall back to the defaults")
    void normalizeRestoresDefaults() {
        PvpConfig.BalanceConfig balance = new PvpConfig.BalanceConfig();
        balance.maxSpreadPercent = 150;
        balance.provisionalMatches = -1;
        balance.upsetPercent = 70;

        balance.normalize();

        assertThat(balance.maxSpreadPercent).isEqualTo(10);
        assertThat(balance.provisionalMatches).isEqualTo(5);
        assertThat(balance.upsetPercent).isEqualTo(35);
    }

    @Test
    @DisplayName("the template's [pvp.balance] keys bind: non-default values survive loading")
    void balanceKeysBind(@TempDir Path dir) {
        Fi dataDirectory = new Fi(dir.toFile());
        ConfigTomlLoader.resolveXcoreToml(dataDirectory).writeString("""
                version = 1

                [pvp.balance]
                enabled = false
                shadow = true
                max_spread_percent = 20
                provisional_matches = 3
                show_odds = false
                upset_percent = 25
                excluded_maps = ["Island Duel"]
                """);

        PvpConfig.BalanceConfig balance = ConfigTomlLoader.loadXcoreConfig(dataDirectory).config.pvp.balance;

        assertThat(balance.enabled).isFalse();
        assertThat(balance.shadow).isTrue();
        assertThat(balance.maxSpreadPercent).isEqualTo(20);
        assertThat(balance.provisionalMatches).isEqualTo(3);
        assertThat(balance.showOdds).isFalse();
        assertThat(balance.upsetPercent).isEqualTo(25);
        assertThat(balance.excludedMaps).containsExactly("Island Duel");
        assertThat(ConfigTomlTemplateWriter.defaultXcoreTomlContent()).contains("[pvp.balance]")
                .contains("max_spread_percent = 10").contains("upset_percent = 35");
    }
}
