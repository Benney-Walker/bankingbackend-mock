package com.bynexlabs.bankingbackendmock.service;

/** A KYC document image and its content type, streamed to the viewer. */
public record KycDocument(byte[] content, String contentType) {
}
