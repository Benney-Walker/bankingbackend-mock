package com.bynexlabs.bankingbackendmock.DTO.common;

/** The "page" object of Spring Data's PagedModel JSON, which bankingbackend's paged endpoints return. */
public record PageMetadata(long size, long number, long totalElements, long totalPages) {
}
