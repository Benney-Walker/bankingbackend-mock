package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.auth.NewPassword;
import com.bynexlabs.bankingbackendmock.config.MockProperties;
import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.exception.UnauthorizedException;
import com.bynexlabs.bankingbackendmock.security.TokenService;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.ResetCodeRecord;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * The three-step password reset (request code, confirm code, new password) with bankingbackend's
 * limits: 10 minutes, 3 tries, one code a minute. No SMS goes out; the code is always
 * mock.password-reset-code (123456 by default).
 */
@Service
@RequiredArgsConstructor
public class PasswordResetMockService {

    private static final Duration CODE_LIFETIME = Duration.ofMinutes(10);
    private static final Duration RESEND_WAIT = Duration.ofMinutes(1);
    private static final int MAX_FAILED_ATTEMPTS = 3;
    private static final String INVALID_CODE_MESSAGE = "Invalid or expired reset code";

    private final MockDataStore store;
    private final MockProperties properties;
    private final TokenService tokenService;
    private final SessionMockService sessionService;
    private final AuditMockService auditService;
    private final Clock clock;

    public void requestResetCode(String staffId) {
        store.locked(() -> {
            StaffRecord staff = store.findStaff(staffId).filter(StaffRecord::isActive)
                    .orElseThrow(() -> new BadRequestException(ErrorCode.RESET_STAFF_INVALID, "Invalid staff Id or Inactive staff account"));
            LocalDateTime now = LocalDateTime.now(clock);
            ResetCodeRecord existing = store.getResetCodes().get(staff.getStaffId());
            if (existing != null && existing.getSentAt().plus(RESEND_WAIT).isAfter(now)) {
                throw new ConflictException(ErrorCode.RESET_CODE_TOO_SOON, "Password can only be sent once in a minute");
            }
            store.getResetCodes().put(staff.getStaffId(), ResetCodeRecord.builder()
                    .staffId(staff.getStaffId())
                    .code(properties.passwordResetCode())
                    .sentAt(now)
                    .expiresAt(now.plus(CODE_LIFETIME))
                    .build());
        });
    }

    /** Returns the short-lived reset token as plain text, as bankingbackend does. */
    public String confirmResetCode(String staffId, String code) {
        return store.locked(() -> {
            StaffRecord staff = store.findStaff(staffId).filter(StaffRecord::isActive)
                    .orElseThrow(() -> new BadRequestException(ErrorCode.INVALID_RESET_CODE, INVALID_CODE_MESSAGE));
            ResetCodeRecord resetCode = store.getResetCodes().get(staff.getStaffId());
            if (resetCode == null) {
                throw new BadRequestException(ErrorCode.INVALID_RESET_CODE, INVALID_CODE_MESSAGE);
            }
            if (resetCode.getExpiresAt().isBefore(LocalDateTime.now(clock))) {
                store.getResetCodes().remove(staff.getStaffId());
                throw new BadRequestException(ErrorCode.INVALID_RESET_CODE, INVALID_CODE_MESSAGE);
            }
            if (!resetCode.getCode().equals(code)) {
                int attempts = resetCode.getFailedAttempts() + 1;
                if (attempts >= MAX_FAILED_ATTEMPTS) {
                    store.getResetCodes().remove(staff.getStaffId());
                } else {
                    resetCode.setFailedAttempts(attempts);
                }
                throw new BadRequestException(ErrorCode.INVALID_RESET_CODE, INVALID_CODE_MESSAGE);
            }
            store.getResetCodes().remove(staff.getStaffId());
            return tokenService.resetToken(staff.getStaffId());
        });
    }

    public void saveNewPassword(NewPassword request) {
        String staffId = tokenService.readResetToken(request.getResetToken())
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.INVALID_RESET_TOKEN, "Invalid reset token"));
        store.locked(() -> {
            StaffRecord staff = store.findStaff(staffId).filter(StaffRecord::isActive)
                    .orElseThrow(() -> new UnauthorizedException(ErrorCode.INVALID_RESET_TOKEN, "Invalid or expired refresh token"));
            if (staff.getPassword().equals(request.getNewPassword())) {
                throw new ConflictException(ErrorCode.PASSWORD_REUSED, "Password has already been used before");
            }
            staff.setPassword(request.getNewPassword());
            staff.setUpdatedAt(LocalDateTime.now(clock));
            sessionService.endAll(staff.getStaffId());
            auditService.record(staff.getStaffId(), AuditAction.STAFF_PASSWORD_RESET, AuditTargetType.STAFF,
                    staff.getStaffId(), null);
        });
    }
}
