package org.xcore.plugin.service.map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.service.map.MapSummaryIndex.Caseless;

import static org.assertj.core.api.Assertions.assertThat;

class MapSummaryIndexTest {

    @Test
    @DisplayName("a key is found whatever its case, for every letter equalsIgnoreCase knows")
    void caselessKeys_hashAlikeWheneverEqualsIgnoreCase() {
        for (int point = 0; point <= Character.MAX_CODE_POINT; point++) {
            String text = "a" + Character.toString(point) + "b";
            int[] variants = {Character.toUpperCase(point), Character.toLowerCase(point), Character.toTitleCase(point),
                    Character.toLowerCase(Character.toUpperCase(point))};
            for (int variant : variants) {
                if (variant == point) continue;
                String other = "A" + Character.toString(variant) + "B";
                assertThat(new Caseless(text).equals(new Caseless(other)))
                        .as("U+%04X and U+%04X", point, variant)
                        .isEqualTo(text.equalsIgnoreCase(other));
            }
        }
    }
}
