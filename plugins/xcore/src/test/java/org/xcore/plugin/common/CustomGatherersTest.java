package org.xcore.plugin.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CustomGatherersTest {

    @Test
    @DisplayName("calculatePagination returns expected metadata")
    void calculatePaginationMetadata() {
        var info = CustomGatherers.calculatePagination(23, 10);

        assertThat(info.totalPages()).isEqualTo(3);
        assertThat(info.clampPage(0)).isEqualTo(1);
        assertThat(info.clampPage(5)).isEqualTo(3);
    }
}
