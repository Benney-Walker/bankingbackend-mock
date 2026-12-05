package com.bynexlabs.bankingbackendmock.controller;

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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** The collector app's endpoints, as bankingbackend's CollectorController (COLLECTOR only). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/collector")
public class CollectorController {

    private final CollectorPaymentMockService paymentService;
    private final CollectorSubmissionMockService submissionService;
    private final CollectorLocationMockService locationService;
    private final AuthenticatedStaffProvider staffProvider;

    @GetMapping("/v1/members")
    public List<CollectorMemberResponse> members() {
        return paymentService.members(staffProvider.getStaff());
    }

    @PostMapping("/v1/payments")
    public CollectorPaymentResponse recordPayment(@Valid @RequestBody CollectorPaymentRequest request) {
        return paymentService.record(request, staffProvider.getStaff());
    }

    @GetMapping("/v1/payments")
    public CollectorDaySummary payments(@RequestParam(required = false)
                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return paymentService.daySummary(staffProvider.getStaff(), date);
    }

    @PostMapping("/v1/locations")
    public LocationBatchResponse recordLocations(@Valid @RequestBody LocationBatchRequest request) {
        return locationService.record(request, staffProvider.getStaff());
    }

    @PostMapping("/v1/submissions")
    public CollectorSubmissionResponse submitDay() {
        return submissionService.submit(staffProvider.getStaff());
    }

    @GetMapping("/v1/submissions")
    public PageResponse<CollectorSubmissionResponse> submissions(@RequestParam(defaultValue = "0") int page,
                                                                 @RequestParam(defaultValue = "20") int size) {
        return submissionService.ownSubmissions(staffProvider.getStaff(), page, size);
    }
}
