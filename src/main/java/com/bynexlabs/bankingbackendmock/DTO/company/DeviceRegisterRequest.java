package com.bynexlabs.bankingbackendmock.DTO.company;

import com.bynexlabs.bankingbackendmock.constant.DevicePlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Fake company backend, POST /api/v1/device-registrations (BrandSite PR #1). */
public record DeviceRegisterRequest(
        @NotBlank(message = "App ID is required")
        @Pattern(regexp = DeviceRegisterRequest.UUID_PATTERN, message = "App ID must be a UUID")
        String appId,
        @NotBlank(message = "Device ID is required")
        @Size(max = 255, message = "Device ID must be at most 255 characters")
        String deviceId,
        @NotBlank(message = "Device name is required")
        @Size(max = 255, message = "Device name must be at most 255 characters")
        String deviceName,
        @NotNull(message = "Platform is required (ANDROID or WINDOWS)")
        DevicePlatform platform) {

    static final String UUID_PATTERN =
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";
}
