package com.bynexlabs.bankingbackendmock.DTO.company;

/** The config-signing public key, for copying into a test build of the apps (never fetched at runtime). */
public record PublicKeyResponse(String keyId, String algorithm, String publicKeyX509Base64, String publicKeyRawBase64) {
}
