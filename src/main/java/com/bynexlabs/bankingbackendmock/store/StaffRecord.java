package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.Gender;
import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.constant.StaffStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A staff member or collector held in memory. The password is kept in plain text: test data only. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffRecord {

    private String staffId;
    private String firstName;
    private String middleName;
    private String lastName;
    private LocalDate dateOfBirth;
    private String phoneNumber;
    private String email;
    private String residentialAddress;
    private Gender gender;
    private UUID branchId;
    @Builder.Default
    private List<Roles> roles = new ArrayList<>();
    private StaffStatus status;
    private String password;
    private String registeredDeviceId;
    private LocalDateTime deviceRegisteredAt;
    private int failedLoginAttempts;
    private LocalDateTime lockedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public boolean hasRole(Roles role) {
        return roles != null && roles.contains(role);
    }

    public boolean isCollector() {
        return hasRole(Roles.COLLECTOR);
    }

    public boolean isActive() {
        return status == StaffStatus.ACTIVE;
    }

    public String fullName() {
        return firstName + " " + lastName;
    }
}
