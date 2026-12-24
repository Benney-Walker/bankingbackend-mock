package com.bynexlabs.bankingbackendmock.DTO.company;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Fake company backend, POST /api/v1/device-activations (BrandSite PR #1). */
public record DeviceActivateRequest(
        @NotBlank(message = "Registration token is required")
        String registrationToken,
        @NotBlank(message = "Setup code is required")
        @Size(max = 64, message = "Setup code is too long")
        String setupCode) {
}
