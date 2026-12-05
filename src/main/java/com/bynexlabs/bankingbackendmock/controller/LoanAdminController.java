package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.loan.LoanApplicationResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanApprovalRequest;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanProductRequest;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanProductResponse;
import com.bynexlabs.bankingbackendmock.DTO.member.KycRejectionRequest;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.LoanMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Loan products and application decisions (ADMINISTRATOR only). */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class LoanAdminController {

    private final AuthenticatedStaffProvider staffProvider;
    private final LoanMockService loanService;

    @PostMapping("/v1/loan-products")
    @ResponseStatus(HttpStatus.CREATED)
    public LoanProductResponse createProduct(@Valid @RequestBody LoanProductRequest request) {
        return loanService.createProduct(request, staffProvider.getStaffId());
    }

    @PutMapping("/v1/loan-products/{productId}")
    public LoanProductResponse updateProduct(@PathVariable Integer productId, @Valid @RequestBody LoanProductRequest request) {
        return loanService.updateProduct(productId, request, staffProvider.getStaffId());
    }

    @PostMapping("/v1/loan-applications/{applicationId}/approve")
    public LoanApplicationResponse approve(@PathVariable UUID applicationId,
                                           @Valid @RequestBody(required = false) LoanApprovalRequest request) {
        return loanService.approve(applicationId, request == null ? null : request.getApprovedAmount(),
                staffProvider.getStaff());
    }

    @PostMapping("/v1/loan-applications/{applicationId}/reject")
    public LoanApplicationResponse reject(@PathVariable UUID applicationId, @Valid @RequestBody KycRejectionRequest request) {
        return loanService.reject(applicationId, request.getReason(), staffProvider.getStaff());
    }
}
