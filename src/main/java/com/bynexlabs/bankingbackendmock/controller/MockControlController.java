package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.mock.MockInfoResponse;
import com.bynexlabs.bankingbackendmock.DTO.mock.MockReleaseResponse;
import com.bynexlabs.bankingbackendmock.DTO.mock.MockServiceStatusRequest;
import com.bynexlabs.bankingbackendmock.DTO.servicestatus.ServiceStatusResponse;
import com.bynexlabs.bankingbackendmock.DTO.settings.FinancialSettingsResponse;
import com.bynexlabs.bankingbackendmock.service.CompanyProvisioningMockService;
import com.bynexlabs.bankingbackendmock.service.FinancialSettingsMockService;
import com.bynexlabs.bankingbackendmock.service.MockControlService;
import com.bynexlabs.bankingbackendmock.service.ServiceStatusMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Mock only, not part of bankingbackend: test switches that stand in for things done elsewhere
 * (a Bynex Labs admin suspending the credit union or releasing a device), plus a reset and a
 * summary of the seeded logins. Open without a token and never suspended.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/mock/v1")
public class MockControlController {

    private final MockControlService controlService;
    private final ServiceStatusMockService serviceStatusService;
    private final CompanyProvisioningMockService provisioningService;
    private final FinancialSettingsMockService financialSettingsService;

    @GetMapping("/info")
    public MockInfoResponse info() {
        return controlService.info();
    }

    @PostMapping("/reset")
    public MockInfoResponse reset() {
        return controlService.reset();
    }

    @PostMapping("/service-status")
    public ServiceStatusResponse serviceStatus(@Valid @RequestBody MockServiceStatusRequest request) {
        return new ServiceStatusResponse(serviceStatusService.setStatus(request.status(), request.reason()));
    }

    /** Empties the financial settings, as a new credit union starts, until a manager saves them. */
    @PostMapping("/financial-settings/empty")
    public FinancialSettingsResponse emptyFinancialSettings() {
        return financialSettingsService.empty();
    }

    @PostMapping("/devices/{deviceId}/release")
    public MockReleaseResponse releaseDevice(@PathVariable String deviceId) {
        return new MockReleaseResponse(provisioningService.release(deviceId));
    }
}
