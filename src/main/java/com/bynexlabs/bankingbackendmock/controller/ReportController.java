package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.report.CollectorCollectionsReport;
import com.bynexlabs.bankingbackendmock.DTO.report.LoanPortfolioReport;
import com.bynexlabs.bankingbackendmock.DTO.report.TransactionReport;
import com.bynexlabs.bankingbackendmock.enums.Roles;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.ReportMockService;
import com.bynexlabs.bankingbackendmock.util.MinimalPdfWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

/** The office reports as JSON, and the same figures as a PDF on the /pdf paths. */
@RestController
@RequestMapping("/api/report")
@RequiredArgsConstructor
public class ReportController {

    private final AuthenticatedStaffProvider staffProvider;
    private final ReportMockService reportService;
    private final Clock clock;

    @GetMapping("/v1/transactions")
    public TransactionReport transactions(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                          @RequestParam(required = false) UUID branchId) {
        return reportService.transactions(from, to, branchId, staffProvider.getStaff(), isAdmin());
    }

    @GetMapping("/v1/transactions/pdf")
    public ResponseEntity<byte[]> transactionsPdf(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                  @RequestParam(required = false) UUID branchId) {
        TransactionReport report = transactions(from, to, branchId);
        return pdf(MinimalPdfWriter.write("Transactions report", reportService.transactionLines(report)),
                "transactions-" + from + "-" + to);
    }

    @GetMapping("/v1/collector-collections")
    public CollectorCollectionsReport collectorCollections(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID branchId) {
        return reportService.collectorCollections(from, to, branchId, staffProvider.getStaff(), isAdmin());
    }

    @GetMapping("/v1/collector-collections/pdf")
    public ResponseEntity<byte[]> collectorCollectionsPdf(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID branchId) {
        CollectorCollectionsReport report = collectorCollections(from, to, branchId);
        return pdf(MinimalPdfWriter.write("Collector collections", reportService.collectorLines(report)),
                "collector-collections-" + from + "-" + to);
    }

    @GetMapping("/v1/loan-portfolio")
    public LoanPortfolioReport loanPortfolio(@RequestParam(required = false) UUID branchId) {
        return reportService.loanPortfolio(branchId, staffProvider.getStaff(), isAdmin());
    }

    @GetMapping("/v1/loan-portfolio/pdf")
    public ResponseEntity<byte[]> loanPortfolioPdf(@RequestParam(required = false) UUID branchId) {
        LoanPortfolioReport report = loanPortfolio(branchId);
        return pdf(MinimalPdfWriter.write("Loan portfolio", reportService.portfolioLines(report)),
                "loan-portfolio-" + LocalDate.now(clock));
    }

    private boolean isAdmin() {
        return staffProvider.hasRole(Roles.ADMINISTRATOR);
    }

    private static ResponseEntity<byte[]> pdf(byte[] file, String name) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name + ".pdf").build().toString())
                .body(file);
    }
}
