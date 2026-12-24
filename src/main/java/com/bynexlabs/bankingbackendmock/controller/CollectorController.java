package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.CreationResult;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorDaySummary;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorMemberResponse;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorPaymentRequest;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorPaymentResponse;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorSubmissionResponse;
import com.bynexlabs.bankingbackendmock.DTO.common.PageResponse;
import com.bynexlabs.bankingbackendmock.DTO.location.LocationBatchRequest;
import com.bynexlabs.bankingbackendmock.DTO.location.LocationBatchResponse;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.CollectorLocationMockService;
import com.bynexlabs.bankingbackendmock.service.CollectorPaymentMockService;
import com.bynexlabs.bankingbackendmock.service.CollectorSubmissionMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The collector app's endpoints: collector accounts only (SecurityConfig). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/collectors/me")
public class CollectorController {

    private final CollectorPaymentMockService paymentService;
    private final CollectorSubmissionMockService submissionService;
    private final CollectorLocationMockService locationService;
    private final AuthenticatedStaffProvider staffProvider;

    @GetMapping("/members")
    public List<CollectorMemberResponse> members() {
        return paymentService.members(staffProvider.getStaff());
    }

    /** 201 for a new payment, 200 with the first one for a resend of the same idempotency key. */
    @PostMapping("/payments")
    public ResponseEntity<CollectorPaymentResponse> recordPayment(@Valid @RequestBody CollectorPaymentRequest request) {
        CreationResult<CollectorPaymentResponse> result = paymentService.record(request, staffProvider.getStaff());
        return result.toResponse("/api/v1/collectors/me/payments/{transactionId}", result.body().transactionId());
    }

    @GetMapping("/payments")
    public CollectorDaySummary payments(@RequestParam(required = false)
                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return paymentService.daySummary(staffProvider.getStaff(), date);
    }

    @GetMapping("/payments/{transactionId}")
    public CollectorPaymentResponse payment(@PathVariable UUID transactionId) {
        return paymentService.get(transactionId, staffProvider.getStaff());
    }

    @PostMapping("/locations")
    public LocationBatchResponse recordLocations(@Valid @RequestBody LocationBatchRequest request) {
        return locationService.record(request, staffProvider.getStaff());
    }

    /** 201 for a new submission, 200 with the waiting one when the day is submitted again. */
    @PostMapping("/submissions")
    public ResponseEntity<CollectorSubmissionResponse> submitDay() {
        CreationResult<CollectorSubmissionResponse> result = submissionService.submit(staffProvider.getStaff());
        return result.toResponse("/api/v1/collectors/me/submissions/{submissionId}", result.body().submissionId());
    }

    @GetMapping("/submissions/{submissionId}")
    public CollectorSubmissionResponse submission(@PathVariable UUID submissionId) {
        return submissionService.ownSubmission(submissionId, staffProvider.getStaff());
    }

    @GetMapping("/submissions")
    public PageResponse<CollectorSubmissionResponse> submissions(@RequestParam(defaultValue = "0") int page,
                                                                 @RequestParam(defaultValue = "20") int size) {
        return submissionService.ownSubmissions(staffProvider.getStaff(), page, size);
    }
}
