package com.bynexlabs.bankingbackendmock.DTO.company;

/**
 * Fake company backend, GET /api/v1/config-public-key: the config-signing key in both encodings
 * (Java takes X.509 DER, Dart libraries usually the raw 32 bytes), for copying into a test build.
 */
public record ConfigPublicKeyResponse(String keyId, String algorithm, String publicKeyX509Base64,
                                      String publicKeyRawBase64) {
}
