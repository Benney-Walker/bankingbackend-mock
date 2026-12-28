package com.bynexlabs.bankingbackendmock.DTO.common;

import java.util.List;

/**
 * Same JSON as Spring Data's PagedModel ({@code {"content": [...], "page": {...}}}), without
 * pulling Spring Data into a mock that has no database.
 */
public record PageResponse<T>(List<T> content, PageMetadata page) {
}
