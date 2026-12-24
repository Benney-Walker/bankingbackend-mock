package com.bynexlabs.bankingbackendmock.DTO.company;

/** A short-lived token (10 minutes) the app keeps in memory until it sends the setup code. */
public record DeviceRegisterResponse(String registrationToken) {
}
