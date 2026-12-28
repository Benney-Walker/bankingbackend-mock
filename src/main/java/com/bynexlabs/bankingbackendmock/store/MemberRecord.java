package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.MembershipStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** A credit union member held in memory. Members never sign in. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MemberRecord {

    private UUID id;
    private String firstName;
    private String middleName;
    private String lastName;
    private LocalDate dateOfBirth;
    private String phoneNumber;
    private String residentialAddress;
    private String occupation;
    private MembershipStatus status;
    private String registeredByStaffId;
    private UUID branchId;
    /** The optional key the registration was sent with (bankingbackend V53). */
    private String idempotencyKey;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** First and last name, as bankingbackend shows members on most responses. */
    public String fullName() {
        return firstName + " " + lastName;
    }

    /** With the middle name when there is one, as on member update proposals. */
    public String fullNameWithMiddle() {
        String middle = middleName == null || middleName.isBlank() ? "" : middleName.trim() + " ";
        return firstName + " " + middle + lastName;
    }
}
