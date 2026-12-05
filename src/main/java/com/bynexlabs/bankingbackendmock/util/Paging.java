package com.bynexlabs.bankingbackendmock.util;

import com.bynexlabs.bankingbackendmock.DTO.common.PageMetadata;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;

import java.util.List;

/** Cuts an in-memory list into the page bankingbackend would have returned. */
public final class Paging {

    public static final int MAX_PAGE_SIZE = 100;

    private Paging() {
    }

    /** bankingbackend's message for a page or size out of range; null when both are fine. */
    public static String problemWith(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            return "page must be 0 or more and size between 1 and " + MAX_PAGE_SIZE;
        }
        return null;
    }

    /** {@code all} must already be in the order the endpoint promises. */
    public static <T> PageResponse<T> page(List<T> all, int page, int size) {
        long total = all.size();
        long totalPages = (total + size - 1) / size;
        int from = (int) Math.min((long) page * size, total);
        int to = (int) Math.min((long) from + size, total);
        return new PageResponse<>(List.copyOf(all.subList(from, to)),
                new PageMetadata(size, page, total, totalPages));
    }
}
