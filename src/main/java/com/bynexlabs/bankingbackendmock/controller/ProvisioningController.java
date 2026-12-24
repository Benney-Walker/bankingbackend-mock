package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.provisioning.ProvisioningRequest;
import com.bynexlabs.bankingbackendmock.DTO.provisioning.ProvisioningResponse;
import com.bynexlabs.bankingbackendmock.DTO.servicestatus.ServiceStatusCommandRequest;
import com.bynexlabs.bankingbackendmock.DTO.servicestatus.ServiceStatusResponse;
import com.bynexlabs.bankingbackendmock.exception.ValidationFailedException;
import com.bynexlabs.bankingbackendmock.service.ProvisioningMockService;
import com.bynexlabs.bankingbackendmock.service.ServiceStatusMockService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;
import java.util.stream.Collectors;

import static com.bynexlabs.bankingbackendmock.constant.StaticResources.PROVISIONING_JOB;
import static com.bynexlabs.bankingbackendmock.constant.StaticResources.PROVISIONING_KEY_HEADER;

/** Called by the company backend, which has no staff token (bankingbackend's ProvisioningController). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/provisioning")
public class ProvisioningController {

    private final ProvisioningMockService provisioningService;
    private final ServiceStatusMockService serviceStatusService;
    private final Validator validator;

    /** The key is checked before the body, so a caller without it learns nothing about the fields. */
    @PostMapping("/setup")
    public ResponseEntity<ProvisioningResponse> provisionUnion(
            @RequestHeader(name = PROVISIONING_KEY_HEADER) String provisioningKey,
            @RequestHeader(name = PROVISIONING_JOB) String jobId,
            @RequestBody ProvisioningRequest request) {
        provisioningService.requireValidKey(provisioningKey);
        requireValid(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(provisioningService.provision(jobId, request));
    }

    @PutMapping("/service-status")
    public ServiceStatusResponse applyServiceStatus(@RequestBody ServiceStatusCommandRequest request) {
        return new ServiceStatusResponse(serviceStatusService.applyCommand(request.command()));
    }

    // Field rules give one 400 with the messages joined and no code, as in bankingbackend.
    private void requireValid(ProvisioningRequest request) {
        Set<ConstraintViolation<ProvisioningRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String messages = violations.stream()
                    .map(ConstraintViolation::getMessage)
                    .sorted()
                    .collect(Collectors.joining("; "));
            throw new ValidationFailedException(messages);
        }
    }
}
