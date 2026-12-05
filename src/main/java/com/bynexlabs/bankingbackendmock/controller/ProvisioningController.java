package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.provisioning.FirstAdministratorRequest;
import com.bynexlabs.bankingbackendmock.DTO.provisioning.FirstAdministratorResponse;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.service.FirstAdministratorMockService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * First-administrator provisioning for the company site. As in bankingbackend, the key is checked
 * before the body is validated, so a caller without the key learns nothing about the fields.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/provisioning")
public class ProvisioningController {

    static final String PROVISIONING_KEY_HEADER = "X-Provisioning-Key";

    private final FirstAdministratorMockService provisioningService;
    private final Validator validator;

    @PostMapping("/v1/first-administrator")
    public ResponseEntity<FirstAdministratorResponse> provisionFirstAdministrator(
            @RequestHeader(name = PROVISIONING_KEY_HEADER, required = false) String provisioningKey,
            @RequestBody FirstAdministratorRequest request) {
        provisioningService.requireValidKey(provisioningKey);
        requireValid(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(provisioningService.provision(request));
    }

    private void requireValid(FirstAdministratorRequest request) {
        Set<ConstraintViolation<FirstAdministratorRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String messages = violations.stream()
                    .map(ConstraintViolation::getMessage)
                    .sorted()
                    .collect(Collectors.joining("; "));
            throw new BadRequestException(messages);
        }
    }
}
