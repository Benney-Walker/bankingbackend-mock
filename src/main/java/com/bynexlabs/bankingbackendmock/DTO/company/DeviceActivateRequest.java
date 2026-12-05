package com.bynexlabs.bankingbackendmock.DTO.company;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Fake company backend, POST /api/v1/provisioning/devices/activate ("Company Backend doc" 3.3). */
public record DeviceActivateRequest(
        @NotBlank(message = "Registration token is required")
        String registrationToken,
        @NotBlank(message = "Setup code is required")
        @Size(max = 64, message = "Setup code can be at most 64 characters")
        String setupCode) {
}
