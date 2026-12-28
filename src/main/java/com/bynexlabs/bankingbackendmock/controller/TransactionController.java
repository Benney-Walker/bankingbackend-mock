package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.CreationResult;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.transaction.AccountBalanceResponse;
import com.bynexlabs.bankingbackendmock.DTO.transaction.TransactionRequest;
import com.bynexlabs.bankingbackendmock.DTO.transaction.TransactionResponse;
import com.bynexlabs.bankingbackendmock.DTO.transaction.TransferRequest;
import com.bynexlabs.bankingbackendmock.constant.Roles;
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
import java.util.UUID;

/** Office money movements, balances, history and statements (managers and agents). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1")
public class TransactionController {

    private static final String TRANSACTION_PATH = "/api/v1/transactions/{transactionId}";

    private final MoneyMovementMockService moneyMovementService;
    private final StatementMockService statementService;
    private final AuthenticatedStaffProvider staffProvider;

    /** 201 for a new transaction, 200 with the first one for a resend of the same idempotency key. */
    @PostMapping("/deposits")
    public ResponseEntity<TransactionResponse> deposit(@Valid @RequestBody TransactionRequest request) {
        return creationResponse(moneyMovementService.deposit(request, staffProvider.getStaff()));
    }

    @PostMapping("/share-purchases")
    public ResponseEntity<TransactionResponse> purchaseShares(@Valid @RequestBody TransactionRequest request) {
        return creationResponse(moneyMovementService.purchaseShares(request, staffProvider.getStaff()));
    }

    @PostMapping("/withdrawals")
    public ResponseEntity<TransactionResponse> withdraw(@Valid @RequestBody TransactionRequest request) {
        return creationResponse(moneyMovementService.withdraw(request, staffProvider.getStaff()));
    }

    @PostMapping("/transfers")
    public ResponseEntity<TransactionResponse> transfer(@Valid @RequestBody TransferRequest request) {
        return creationResponse(moneyMovementService.transfer(request, staffProvider.getStaff()));
    }

    @GetMapping("/transactions/{transactionId}")
    public TransactionResponse getTransaction(@PathVariable UUID transactionId) {
        return moneyMovementService.getTransaction(transactionId);
    }

    @GetMapping("/accounts/{accountNumber}")
    public AccountBalanceResponse getAccount(@PathVariable String accountNumber) {
        return moneyMovementService.getAccount(accountNumber);
    }

    @GetMapping("/accounts/{accountNumber}/transactions")
    public PageResponse<TransactionResponse> history(@PathVariable String accountNumber,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return moneyMovementService.history(accountNumber, page, size);
    }

    @GetMapping("/accounts/{accountNumber}/statement")
    public ResponseEntity<byte[]> statement(@PathVariable String accountNumber,
                                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        byte[] pdf = statementService.statementPdf(accountNumber, from, to, staffProvider.getStaff(),
                staffProvider.hasRole(Roles.MANAGER));
        String fileName = "statement-" + accountNumber.trim().replaceAll("[^0-9A-Za-z-]", "") + "-" + from + "-" + to + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(fileName).build().toString())
                .body(pdf);
    }

    private static ResponseEntity<TransactionResponse> creationResponse(CreationResult<TransactionResponse> result) {
        return result.toResponse(TRANSACTION_PATH, result.body().getTransactionId());
    }
}
