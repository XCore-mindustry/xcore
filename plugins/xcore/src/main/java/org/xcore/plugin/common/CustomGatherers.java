package org.xcore.plugin.common;

/**
 * Pagination helpers.
 */
public final class CustomGatherers {

    private CustomGatherers() {}

    /**
     * Calculates pagination metadata without consuming elements.
     */
    public static <T> PaginationInfo calculatePagination(long totalElements, int pageSize) {
        int totalPages = (int) Math.ceil((double) totalElements / pageSize);
        return new PaginationInfo(totalElements, pageSize, totalPages);
    }

    /**
     * Pagination metadata.
     */
    public record PaginationInfo(long totalElements, int pageSize, int totalPages) {
        public int clampPage(int page) {
            if (page < 1) return 1;
            if (page > totalPages) return totalPages;
            return page;
        }
    }
}
