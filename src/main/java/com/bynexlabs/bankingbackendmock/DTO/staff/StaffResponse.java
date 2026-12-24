package com.bynexlabs.bankingbackendmock.DTO.staff;

import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.constant.StaffStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Staff record as returned to administrators. Deliberately has no password field. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class StaffResponse {

    private String staffId;
    private String firstName;
    private String middleName;
    private String lastName;
    private LocalDate dateOfBirth;
    private String phoneNumber;
    private String email;
    private String residentialAddress;
    /** Added 2026-11-23 (owner) for the own-profile endpoint; also on every staff response. */
    private UUID branchId;
    /** When the collector's current phone was registered; null when none is (V42). */
    private LocalDateTime deviceRegisteredAt;
    private String branchName;
    /** When the account was locked after 5 wrong passwords; null when it isn't (V47). */
    private LocalDateTime lockedAt;
    private StaffStatus status;
    private List<Roles> roles;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
