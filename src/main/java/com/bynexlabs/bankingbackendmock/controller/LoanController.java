package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.CreationResult;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanApplicationRequest;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanApplicationResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanApplicationStatusRequest;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanProductRequest;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanProductResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanResponse;
import com.bynexlabs.bankingbackendmock.constant.ApplicationStatus;
import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.LoanMockService;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Loan products, applications and loans. Managers only for product changes and reviews (SecurityConfig). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1")
public class LoanController {

    private final LoanMockService loanService;
    private final AuthenticatedStaffProvider staffProvider;

    /** Managers see every product; agents only those on offer. */
    @GetMapping("/loan-products")
    public List<LoanProductResponse> products() {
        return loanService.products(staffProvider.hasRole(Roles.MANAGER));
    }

    @GetMapping("/loan-products/{productId}")
    public LoanProductResponse product(@PathVariable Integer productId) {
        return loanService.product(productId, staffProvider.hasRole(Roles.MANAGER));
    }

    @PostMapping("/loan-products")
    public ResponseEntity<LoanProductResponse> createProduct(@Valid @RequestBody LoanProductRequest request) {
        LoanProductResponse product = loanService.createProduct(request, staffProvider.getStaffId());
        return CreationResult.created(product).toResponse("/api/v1/loan-products/{productId}", product.id());
    }

    @PutMapping("/loan-products/{productId}")
    public LoanProductResponse updateProduct(@PathVariable Integer productId,
                                             @Valid @RequestBody LoanProductRequest request) {
        return loanService.updateProduct(productId, request, staffProvider.getStaffId());
    }

    /** 201 for a new application; a resend of the optional idempotency key answers 200 with the first. */
    @PostMapping("/loan-applications")
    public ResponseEntity<LoanApplicationResponse> apply(@Valid @RequestBody LoanApplicationRequest request) {
        CreationResult<LoanApplicationResponse> application = loanService.apply(request, staffProvider.getStaff());
        return application.toResponse("/api/v1/loan-applications/{applicationId}", application.body().id());
    }

    @GetMapping("/loan-applications")
    public PageResponse<LoanApplicationResponse> applications(@RequestParam(required = false) ApplicationStatus status,
                                                              @RequestParam(required = false) UUID memberId,
                                                              @RequestParam(defaultValue = "0") int page,
                                                              @RequestParam(defaultValue = "20") int size) {
        return loanService.applications(status, memberId, page, size);
    }

    @GetMapping("/loan-applications/{applicationId}")
    public LoanApplicationResponse application(@PathVariable UUID applicationId) {
        return loanService.application(applicationId);
    }

    /** APPROVED pays out at once (approvedAmount optional, can only lower); REJECTED needs a reason. */
    @PatchMapping("/loan-applications/{applicationId}/status")
    public LoanApplicationResponse review(@PathVariable UUID applicationId,
                                          @Valid @RequestBody LoanApplicationStatusRequest request) {
        StaffRecord manager = staffProvider.getStaff();
        if (ApplicationStatus.valueOf(request.getStatus()) == ApplicationStatus.REJECTED) {
            return loanService.reject(applicationId, request.getReason(), manager);
        }
        return loanService.approve(applicationId, request.getApprovedAmount(), manager);
    }

    @GetMapping("/members/{memberId}/loans")
    public List<LoanResponse> memberLoans(@PathVariable UUID memberId) {
        return loanService.memberLoans(memberId);
    }

    @GetMapping("/loans/{loanId}")
    public LoanResponse loan(@PathVariable UUID loanId) {
        return loanService.loan(loanId);
    }
}
