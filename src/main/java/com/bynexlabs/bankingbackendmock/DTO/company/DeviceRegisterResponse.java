package com.bynexlabs.bankingbackendmock.DTO.company;

/** A short-lived token the app keeps in memory until it sends the setup code. */
public record DeviceRegisterResponse(String registrationToken, long expiresInSeconds) {
}
