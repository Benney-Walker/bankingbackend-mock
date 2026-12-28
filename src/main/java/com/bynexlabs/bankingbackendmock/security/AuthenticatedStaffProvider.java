package com.bynexlabs.bankingbackendmock.security;

import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.exception.UnauthorizedException;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** The signed-in staff member of the current request, as bankingbackend's provider of the same name. */
@Component
@RequiredArgsConstructor
public class AuthenticatedStaffProvider {

    private final MockDataStore store;

    public String getStaffId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            throw new UnauthorizedException(ErrorCode.AUTHENTICATION_REQUIRED, "Authentication required");
        }
        return authentication.getName();
    }

    public StaffRecord getStaff() {
        String staffId = getStaffId();
        return store.locked(() -> store.findStaff(staffId))
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.STAFF_NOT_FOUND_OR_INACTIVE, "Staff account not found or inactive"));
    }

    public boolean hasRole(Roles role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> role.name().equals(authority.getAuthority()));
    }
}
