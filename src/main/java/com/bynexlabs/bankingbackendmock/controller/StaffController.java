package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.CreationResult;
import com.bynexlabs.bankingbackendmock.DTO.location.LocationPointResponse;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffDetails;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffResponse;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffRolesRequest;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffStatusRequest;
import com.bynexlabs.bankingbackendmock.DTO.staff.StaffUpdateRequest;
import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.constant.StaffStatus;
import com.bynexlabs.bankingbackendmock.security.AuthenticatedStaffProvider;
import com.bynexlabs.bankingbackendmock.service.CollectorLocationMockService;
import com.bynexlabs.bankingbackendmock.service.StaffMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Staff management and the office's view of collectors, as bankingbackend's StaffController. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1")
public class StaffController {

    private final StaffMockService staffService;
    private final CollectorLocationMockService locationService;
    private final AuthenticatedStaffProvider staffProvider;

    @GetMapping("/staff")
    public ResponseEntity<List<StaffResponse>> listStaff() {
        return ResponseEntity.ok(staffService.listStaff(staffProvider.getStaff()));
    }

    @GetMapping("/staff/me")
    public StaffResponse getOwnProfile() {
        return staffService.getStaff(staffProvider.getStaffId());
    }

    /** Releases the collector's phone and signs them out; answers the collector's record. */
    @DeleteMapping("/collectors/{staffId}/device")
    public StaffResponse releaseCollectorDevice(@PathVariable String staffId) {
        return staffService.releaseCollectorDevice(staffId, staffProvider.getStaff(), staffProvider.hasRole(Roles.MANAGER));
    }

    @GetMapping("/collectors/{collectorStaffId}/locations")
    public List<LocationPointResponse> collectorTrail(@PathVariable String collectorStaffId,
                                                      @RequestParam(required = false)
                                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return locationService.trail(collectorStaffId, date, staffProvider.getStaff(),
                staffProvider.hasRole(Roles.MANAGER));
    }

    @GetMapping("/staff/{staffId}")
    public StaffResponse getStaff(@PathVariable String staffId) {
        return staffService.getStaff(staffId);
    }

    @PutMapping("/staff/{staffId}")
    public StaffResponse updateStaff(@PathVariable String staffId, @Valid @RequestBody StaffUpdateRequest request) {
        return staffService.updateStaffProfile(staffId, request);
    }

    @PutMapping("/staff/{staffId}/roles")
    public StaffResponse updateRoles(@PathVariable String staffId, @Valid @RequestBody StaffRolesRequest request) {
        return staffService.updateStaffRoles(staffId, request, staffProvider.getStaffId());
    }

    /** INACTIVE deactivates (and signs out), ACTIVE reactivates. */
    @PatchMapping("/staff/{staffId}/status")
    public StaffResponse changeStaffStatus(@PathVariable String staffId,
                                           @Valid @RequestBody StaffStatusRequest request) {
        if (StaffStatus.valueOf(request.getStatus()) == StaffStatus.INACTIVE) {
            return staffService.deactivateStaff(staffId, staffProvider.getStaffId());
        }
        return staffService.reactivateStaff(staffId, staffProvider.getStaffId());
    }

    @DeleteMapping("/staff/{staffId}/lock")
    public StaffResponse unlock(@PathVariable String staffId) {
        return staffService.unlock(staffId, staffProvider.getStaffId());
    }

    /** 201 with the new staff record; no password is set (the welcome SMS links to the reset website). */
    @PostMapping("/staff")
    public ResponseEntity<StaffResponse> addNewStaff(@Valid @RequestBody StaffDetails staffDetails) {
        StaffResponse staff = staffService.addNewStaff(staffDetails, staffProvider.getStaffId());
        return CreationResult.created(staff).toResponse("/api/v1/staff/{staffId}", staff.getStaffId());
    }
}
