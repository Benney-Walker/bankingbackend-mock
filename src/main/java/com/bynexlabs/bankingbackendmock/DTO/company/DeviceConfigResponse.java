package com.bynexlabs.bankingbackendmock.DTO.company;

/**
 * Fake company backend: the answer to POST /api/v1/device-activations. Only the signed config is
 * returned, not the name and address as plain fields, so the apps read them only after verifying it.
 */
public record DeviceConfigResponse(String config) {
}
