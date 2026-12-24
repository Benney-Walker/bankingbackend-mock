package com.bynexlabs.bankingbackendmock.store;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** A password reset code "sent" to a staff member. The mock sends no SMS; the code is mock.password-reset-code. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResetCodeRecord {

    private String staffId;
    private String code;
    private LocalDateTime sentAt;
    private LocalDateTime expiresAt;
    private int failedAttempts;
}
