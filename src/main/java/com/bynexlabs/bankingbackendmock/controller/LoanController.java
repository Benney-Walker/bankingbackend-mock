package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanApplicationRequest;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanApplicationResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanProductResponse;
import com.bynexlabs.bankingbackendmock.DTO.loan.LoanResponse;
import com.bynexlabs.bankingbackendmock.enums.ApplicationStatus;
import com.bynexlabs.bankingbackendmock.enums.Roles;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.LoanMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Loans for agents and administrators: products, applications and loans. */
@RestController
@RequestMapping("/api/loan")
@RequiredArgsConstructor
public class LoanController {

    private final AuthenticatedStaffProvider staffProvider;
    private final LoanMockService loanService;

    @GetMapping("/v1/products")
    public List<LoanProductResponse> products() {
        return loanService.products(staffProvider.hasRole(Roles.ADMINISTRATOR));
    }

    @PostMapping("/v1/applications")
    @ResponseStatus(HttpStatus.CREATED)
    public LoanApplicationResponse apply(@Valid @RequestBody LoanApplicationRequest request) {
        return loanService.apply(request, staffProvider.getStaff());
    }

    @GetMapping("/v1/applications")
    public PageResponse<LoanApplicationResponse> applications(@RequestParam(required = false) ApplicationStatus status,
                                                              @RequestParam(required = false) UUID memberId,
                                                              @RequestParam(defaultValue = "0") int page,
                                                              @RequestParam(defaultValue = "20") int size) {
        return loanService.applications(status, memberId, page, size);
    }

    @GetMapping("/v1/applications/{applicationId}")
    public LoanApplicationResponse application(@PathVariable UUID applicationId) {
        return loanService.application(applicationId);
    }

    @GetMapping("/v1/members/{memberId}/loans")
    public List<LoanResponse> memberLoans(@PathVariable UUID memberId) {
        return loanService.memberLoans(memberId);
    }

    @GetMapping("/v1/loans/{loanId}")
    public LoanResponse loan(@PathVariable UUID loanId) {
        return loanService.loan(loanId);
    }
}
