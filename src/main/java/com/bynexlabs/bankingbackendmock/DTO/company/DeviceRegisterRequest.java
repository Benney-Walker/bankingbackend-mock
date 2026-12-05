package com.bynexlabs.bankingbackendmock.DTO.company;

import com.bynexlabs.bankingbackendmock.enums.DevicePlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Fake company backend, POST /api/v1/provisioning/devices/register ("Company Backend doc" 3.2). */
public record DeviceRegisterRequest(
        @NotBlank(message = "App ID is required")
        @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                message = "App ID must be a UUID")
        String appId,
        @NotBlank(message = "Device ID is required")
        @Size(max = 255, message = "Device ID can be at most 255 characters")
        String deviceId,
        @NotNull(message = "Platform is required")
        DevicePlatform platform) {
}
