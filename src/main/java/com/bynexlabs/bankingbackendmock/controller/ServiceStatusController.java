package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.servicestatus.ServiceStatusCommandRequest;
import com.bynexlabs.bankingbackendmock.DTO.servicestatus.ServiceStatusResponse;
import com.bynexlabs.bankingbackendmock.service.ServiceStatusMockService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Suspension and reactivation by a signed command from the company backend ("Company Backend doc" 4.2). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/provisioning")
public class ServiceStatusController {

    private final ServiceStatusMockService serviceStatusService;

    @PutMapping("/v1/service-status")
    public ServiceStatusResponse applyServiceStatus(@RequestBody ServiceStatusCommandRequest request) {
        return new ServiceStatusResponse(serviceStatusService.applyCommand(request.command()));
    }
}
