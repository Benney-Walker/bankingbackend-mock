package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.location.LocationPointResponse;
import com.bynexlabs.bankingbackendmock.enums.Roles;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.CollectorLocationMockService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** A collector's day trail for the office (agents own branch, administrators all). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/transaction/v1/collector-locations")
public class CollectorLocationController {

    private final CollectorLocationMockService locationService;
    private final AuthenticatedStaffProvider staffProvider;

    @GetMapping("/{collectorStaffId}")
    public List<LocationPointResponse> trail(@PathVariable String collectorStaffId,
                                             @RequestParam(required = false)
                                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return locationService.trail(collectorStaffId, date, staffProvider.getStaff(),
                staffProvider.hasRole(Roles.ADMINISTRATOR));
    }
}
