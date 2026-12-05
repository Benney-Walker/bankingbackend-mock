package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.transaction.AccountBalanceResponse;
import com.bynexlabs.bankingbackendmock.DTO.transaction.TransactionRequest;
import com.bynexlabs.bankingbackendmock.DTO.transaction.TransactionResponse;
import com.bynexlabs.bankingbackendmock.DTO.transaction.TransferRequest;
import com.bynexlabs.bankingbackendmock.enums.Roles;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.MoneyMovementMockService;
import com.bynexlabs.bankingbackendmock.service.StatementMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Office money movements, balances, history and statements (administrators and agents). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/transaction")
public class TransactionController {

    private final MoneyMovementMockService moneyMovementService;
    private final StatementMockService statementService;
    private final AuthenticatedStaffProvider staffProvider;

    @PostMapping("/v1/deposit")
    public TransactionResponse deposit(@Valid @RequestBody TransactionRequest request) {
        return moneyMovementService.deposit(request, staffProvider.getStaff());
    }

    @PostMapping("/v1/share-purchase")
    public TransactionResponse purchaseShares(@Valid @RequestBody TransactionRequest request) {
        return moneyMovementService.purchaseShares(request, staffProvider.getStaff());
    }

    @PostMapping("/v1/withdrawal")
    public TransactionResponse withdraw(@Valid @RequestBody TransactionRequest request) {
        return moneyMovementService.withdraw(request, staffProvider.getStaff());
    }

    @PostMapping("/v1/transfer")
    public TransactionResponse transfer(@Valid @RequestBody TransferRequest request) {
        return moneyMovementService.transfer(request, staffProvider.getStaff());
    }

    @GetMapping("/v1/account/{accountNumber}")
    public AccountBalanceResponse getAccount(@PathVariable String accountNumber) {
        return moneyMovementService.getAccount(accountNumber);
    }

    @GetMapping("/v1/history/{accountNumber}")
    public PageResponse<TransactionResponse> history(@PathVariable String accountNumber,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return moneyMovementService.history(accountNumber, page, size);
    }

    @GetMapping("/v1/statement/{accountNumber}")
    public ResponseEntity<byte[]> statement(@PathVariable String accountNumber,
                                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        byte[] pdf = statementService.statementPdf(accountNumber, from, to, staffProvider.getStaff(),
                staffProvider.hasRole(Roles.ADMINISTRATOR));
        String fileName = "statement-" + accountNumber.trim().replaceAll("[^0-9A-Za-z-]", "") + "-" + from + "-" + to + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(fileName).build().toString())
                .body(pdf);
    }
}
