package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.ledger.TrialBalanceResponse;
import com.bynexlabs.bankingbackendmock.service.LedgerMockService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The trial balance (ADMINISTRATOR only). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/admin/ledger")
public class LedgerController {

    private final LedgerMockService ledgerService;

    @GetMapping("/v1/trial-balance")
    public TrialBalanceResponse trialBalance() {
        return ledgerService.trialBalance();
    }
}
