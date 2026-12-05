package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.company.DeviceActivateRequest;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceActivateResponse;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceRegisterRequest;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceRegisterResponse;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceStatusRequest;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceStatusResponse;
import com.bynexlabs.bankingbackendmock.DTO.company.PublicKeyResponse;
import com.bynexlabs.bankingbackendmock.service.CompanyProvisioningMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Fake company backend: the apps' device setup ("Company Backend doc" Part 3), served by the mock
 * so COMPANY_BACKEND_URL can point at it. Public, like the real one.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/provisioning")
public class CompanyProvisioningController {

    private final CompanyProvisioningMockService provisioningService;

    @PostMapping("/devices/register")
    public DeviceRegisterResponse register(@Valid @RequestBody DeviceRegisterRequest request) {
        return provisioningService.register(request);
    }

    @PostMapping("/devices/activate")
    public DeviceActivateResponse activate(@Valid @RequestBody DeviceActivateRequest request) {
        return provisioningService.activate(request);
    }

    @PostMapping("/devices/status")
    public DeviceStatusResponse status(@Valid @RequestBody DeviceStatusRequest request) {
        return provisioningService.status(request.config());
    }

    @GetMapping("/public-key")
    public PublicKeyResponse publicKey() {
        return provisioningService.publicKey();
    }
}
