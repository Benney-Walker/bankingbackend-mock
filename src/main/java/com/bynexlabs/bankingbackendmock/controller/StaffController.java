package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.staff.StaffDetails;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffResponse;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffRolesRequest;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffUpdateRequest;
import com.bynexlabs.bankingbackendmock.enums.Roles;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.StaffMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Staff management, as bankingbackend's StaffController (agents and administrators; add-staff administrators only). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/staff")
public class StaffController {

    private final StaffMockService staffService;
    private final AuthenticatedStaffProvider staffProvider;

    @GetMapping("/v1/all-staff")
    public ResponseEntity<List<StaffResponse>> listStaff() {
        return ResponseEntity.ok(staffService.listStaff(staffProvider.getStaff()));
    }

    @GetMapping("/v1/me")
    public StaffResponse getOwnProfile() {
        return staffService.getStaff(staffProvider.getStaffId());
    }

    @PostMapping("/v1/collectors/{staffId}/release-device")
    public ResponseEntity<Void> releaseCollectorDevice(@PathVariable String staffId) {
        staffService.releaseCollectorDevice(staffId, staffProvider.getStaff(), staffProvider.hasRole(Roles.ADMINISTRATOR));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/v1/staff-details/{staffId}")
    public StaffResponse getStaff(@PathVariable String staffId) {
        return staffService.getStaff(staffId);
    }

    @PutMapping("/v1/update-staff/{staffId}")
    public StaffResponse updateStaff(@PathVariable String staffId, @Valid @RequestBody StaffUpdateRequest request) {
        return staffService.updateStaffProfile(staffId, request);
    }

    @PutMapping("/v1/update-roles/{staffId}")
    public StaffResponse updateRoles(@PathVariable String staffId, @Valid @RequestBody StaffRolesRequest request) {
        return staffService.updateStaffRoles(staffId, request, staffProvider.getStaffId());
    }

    @PostMapping("/v1/deactivate/{staffId}")
    public StaffResponse deactivateStaff(@PathVariable String staffId) {
        return staffService.deactivateStaff(staffId, staffProvider.getStaffId());
    }

    @PostMapping("/v1/reactivate/{staffId}")
    public StaffResponse reactivateStaff(@PathVariable String staffId) {
        return staffService.reactivateStaff(staffId, staffProvider.getStaffId());
    }

    /** An empty 200, as bankingbackend answers. */
    @PostMapping("/v1/add-staff")
    public ResponseEntity<Void> addNewStaff(@Valid @RequestBody StaffDetails staffDetails) {
        staffService.addNewStaff(staffDetails, staffProvider.getStaffId());
        return ResponseEntity.ok().build();
    }
}
