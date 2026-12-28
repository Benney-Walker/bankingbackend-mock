package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.company.ConfigPublicKeyResponse;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceActivateRequest;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceConfigResponse;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceRegisterRequest;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceRegisterResponse;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceStatusRequest;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceStatusResponse;
import com.bynexlabs.bankingbackendmock.service.CompanyProvisioningMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The fake company backend: the apps' setup calls, on the paths of BrandSite PR #1. The real ones
 * are on Bynex Labs' server, not the credit union's, so the mock serves them without a token and
 * keeps answering while the credit union is suspended (SecurityConfig, ServiceSuspensionFilter).
 */
@RequiredArgsConstructor
@RestController
public class CompanyDevicesController {

    public static final String DEVICE_REGISTRATIONS = "/api/v1/device-registrations";
    public static final String DEVICE_ACTIVATIONS = "/api/v1/device-activations";
    public static final String DEVICE_STATUS_CHECKS = "/api/v1/device-status-checks";
    public static final String CONFIG_PUBLIC_KEY = "/api/v1/config-public-key";

    /** Every path above, for the security rules and the suspension filter. */
    public static final String[] PATHS = {DEVICE_REGISTRATIONS, DEVICE_ACTIVATIONS, DEVICE_STATUS_CHECKS,
            CONFIG_PUBLIC_KEY};

    private final CompanyProvisioningMockService provisioningService;

    @PostMapping(DEVICE_REGISTRATIONS)
    public DeviceRegisterResponse register(@Valid @RequestBody DeviceRegisterRequest request) {
        return provisioningService.register(request);
    }

    @PostMapping(DEVICE_ACTIVATIONS)
    public DeviceConfigResponse activate(@Valid @RequestBody DeviceActivateRequest request) {
        return provisioningService.activate(request);
    }

    // POST, as in the company backend: the signed config is too long and too sensitive for a URL.
    @PostMapping(DEVICE_STATUS_CHECKS)
    public DeviceStatusResponse status(@Valid @RequestBody DeviceStatusRequest request) {
        return provisioningService.status(request.config());
    }

    @GetMapping(CONFIG_PUBLIC_KEY)
    public ConfigPublicKeyResponse publicKey() {
        return provisioningService.publicKey();
    }
}
