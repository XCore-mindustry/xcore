package org.xcore.plugin.common;

/** How many pages a list takes. An empty list has none. */
public record Pagination(int totalPages) {

    public static Pagination of(long elements, int pageSize) {
        return new Pagination((int) Math.ceil((double) elements / pageSize));
    }

    public int clampPage(int page) {
        if (page < 1) return 1;
        return Math.min(page, totalPages);
    }
}
