package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.auth.LoginRequest;
import com.bynexlabs.bankingbackendmock.DTO.auth.LoginResponse;
import com.bynexlabs.bankingbackendmock.DTO.auth.RefreshRequest;
import com.bynexlabs.bankingbackendmock.DTO.auth.TokenResponse;
import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ForbiddenException;
import com.bynexlabs.bankingbackendmock.exception.UnauthorizedException;
import com.bynexlabs.bankingbackendmock.security.TokenService;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Sign-in, refresh and logout with bankingbackend's rules and messages: collectors use their own
 * endpoints, one registered phone per collector, 5 wrong passwords lock the account, and a
 * collector whose day was approved can't sign in again until tomorrow.
 */
@Service
@RequiredArgsConstructor
public class AuthMockService {

    private static final int LOCK_AFTER = 5;
    private static final String WRONG_CREDENTIALS = "Invalid ID or password";
    private static final String LOCKED_MESSAGE = "This account is locked after " + LOCK_AFTER
            + " wrong passwords. Ask an administrator to unlock it";

    private final MockDataStore store;
    private final SessionMockService sessionService;
    private final TokenService tokenService;
    private final CollectorSubmissionMockService submissionService;
    private final AuditMockService auditService;
    private final Clock clock;

    public LoginResponse staffLogin(LoginRequest request) {
        return store.locked(() -> {
            StaffRecord staff = authenticate(request);
            if (staff.isCollector()) {
                throw new ForbiddenException(ErrorCode.COLLECTOR_MUST_USE_APP, "Collectors sign in through the collector app");
            }
            return signIn(staff, null, "desktop app");
        });
    }

    public LoginResponse collectorLogin(LoginRequest request) {
        return store.locked(() -> {
            StaffRecord staff = authenticate(request);
            if (!staff.isCollector()) {
                throw new ForbiddenException(ErrorCode.NOT_A_COLLECTOR_ACCOUNT, "Only collector accounts can sign in here");
            }
            if (submissionService.isClosedForToday(staff.getStaffId())) {
                throw new ForbiddenException(ErrorCode.COLLECTIONS_APPROVED_SIGN_IN_TOMORROW, "Your collections for today have been approved. You can sign in again tomorrow");
            }
            requireRegisteredDevice(staff, request.getDeviceId());
            return signIn(staff, request.getDeviceId().trim(), "collector app");
        });
    }

    /** A collector's refresh token can't be swapped for a desktop session. */
    public TokenResponse refreshStaffToken(RefreshRequest request) {
        return refresh(request, false);
    }

    public TokenResponse refreshCollectorToken(RefreshRequest request) {
        return refresh(request, true);
    }

    /** Always succeeds, so it reveals nothing about the token. */
    public void logout(RefreshRequest request) {
        store.locked(() -> sessionService.end(request.getRefreshToken()));
    }

    // Locked and inactive accounts are refused before the password is checked, as Spring
    // Security's checks run in bankingbackend.
    private StaffRecord authenticate(LoginRequest request) {
        Optional<StaffRecord> found = store.findStaff(request.getStaffId());
        if (found.isEmpty()) {
            auditService.record(null, AuditAction.LOGIN_FAILED, AuditTargetType.STAFF, request.getStaffId(),
                    "Unknown staff ID");
            throw new UnauthorizedException(ErrorCode.INVALID_CREDENTIALS, WRONG_CREDENTIALS);
        }
        StaffRecord staff = found.get();
        if (staff.getLockedAt() != null) {
            auditService.record(null, AuditAction.LOGIN_FAILED, AuditTargetType.STAFF, staff.getStaffId(), "Account locked");
            throw new ForbiddenException(ErrorCode.ACCOUNT_LOCKED, LOCKED_MESSAGE);
        }
        if (!staff.isActive()) {
            auditService.record(null, AuditAction.LOGIN_FAILED, AuditTargetType.STAFF, staff.getStaffId(),
                    "Account not active");
            throw new UnauthorizedException(ErrorCode.INVALID_CREDENTIALS, WRONG_CREDENTIALS);
        }
        if (!staff.getPassword().equals(request.getPassword())) {
            countWrongPassword(staff);
            throw new UnauthorizedException(ErrorCode.INVALID_CREDENTIALS, WRONG_CREDENTIALS);
        }
        staff.setFailedLoginAttempts(0);
        return staff;
    }

    private void countWrongPassword(StaffRecord staff) {
        int attempts = staff.getFailedLoginAttempts() + 1;
        staff.setFailedLoginAttempts(attempts);
        auditService.record(null, AuditAction.LOGIN_FAILED, AuditTargetType.STAFF, staff.getStaffId(),
                "Wrong password (" + attempts + " in a row)");
        if (attempts >= LOCK_AFTER) {
            staff.setLockedAt(LocalDateTime.now(clock));
            auditService.record(null, AuditAction.STAFF_LOCKED, AuditTargetType.STAFF, staff.getStaffId(),
                    LOCK_AFTER + " wrong passwords");
        }
    }

    // Owner decision 2026-11-23: the first phone a collector signs in on is theirs until released.
    private void requireRegisteredDevice(StaffRecord collector, String deviceId) {
        if (deviceId == null || deviceId.isBlank()) {
            throw new BadRequestException(ErrorCode.DEVICE_ID_REQUIRED, "deviceId is required to sign in to the collector app");
        }
        String device = deviceId.trim();
        if (collector.getRegisteredDeviceId() == null) {
            collector.setRegisteredDeviceId(device);
            collector.setDeviceRegisteredAt(LocalDateTime.now(clock));
            auditService.record(null, AuditAction.COLLECTOR_DEVICE_REGISTERED, AuditTargetType.STAFF,
                    collector.getStaffId(), null);
            return;
        }
        if (!collector.getRegisteredDeviceId().equals(device)) {
            throw new ForbiddenException(ErrorCode.OTHER_PHONE_REGISTERED, "This account is registered to another phone. "
                    + "Ask your branch's agent or an administrator to release it");
        }
    }

    private LoginResponse signIn(StaffRecord staff, String deviceId, String app) {
        SessionStart session = sessionService.start(staff.getStaffId(), deviceId);
        List<String> roles = roleNames(staff);
        auditService.record(staff.getStaffId(), AuditAction.LOGIN_SUCCEEDED, AuditTargetType.STAFF,
                staff.getStaffId(), "Signed in on the " + app);
        return LoginResponse.builder()
                .staffName(staff.getFirstName().toUpperCase(Locale.ENGLISH) + " "
                        + staff.getLastName().toUpperCase(Locale.ENGLISH))
                .roles(roles)
                .authToken(tokenService.accessToken(staff.getStaffId(), roles, session.sessionId()))
                .refreshToken(session.refreshToken())
                .build();
    }

    private TokenResponse refresh(RefreshRequest request, boolean collectorEndpoint) {
        return store.locked(() -> {
            SessionStart rotated = sessionService.rotate(request.getRefreshToken(), request.getDeviceId());
            StaffRecord staff = store.findStaff(sessionService.staffIdOf(rotated.sessionId()))
                    .filter(StaffRecord::isActive)
                    .orElseThrow(() -> new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN, SessionMockService.INVALID));
            if (staff.isCollector() != collectorEndpoint) {
                throw new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN, SessionMockService.INVALID);
            }
            String accessToken = tokenService.accessToken(staff.getStaffId(), roleNames(staff), rotated.sessionId());
            return new TokenResponse(accessToken, rotated.refreshToken());
        });
    }

    private static List<String> roleNames(StaffRecord staff) {
        return staff.getRoles().stream().map(Roles::name).toList();
    }
}
