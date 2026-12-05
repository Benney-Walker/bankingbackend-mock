package com.bynexlabs.bankingbackendmock.DTO.company;

/** The Ed25519-signed config (compact JWS) with the credit union's name and backend address. */
public record DeviceActivateResponse(String config) {
}
