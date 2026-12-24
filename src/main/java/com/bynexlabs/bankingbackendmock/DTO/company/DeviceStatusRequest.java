package com.bynexlabs.bankingbackendmock.DTO.company;

import jakarta.validation.constraints.NotBlank;

/** Fake company backend, POST /api/v1/device-status-checks: the stored config, exactly as received. */
public record DeviceStatusRequest(@NotBlank(message = "Config is required") String config) {
}
