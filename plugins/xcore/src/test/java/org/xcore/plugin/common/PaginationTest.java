package org.xcore.plugin.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PaginationTest {

    @Test
    @DisplayName("pages are counted and clamped")
    void countsAndClampsPages() {
        var info = Pagination.of(23, 10);

        assertThat(info.totalPages()).isEqualTo(3);
        assertThat(info.clampPage(0)).isEqualTo(1);
        assertThat(info.clampPage(5)).isEqualTo(3);
    }
}
