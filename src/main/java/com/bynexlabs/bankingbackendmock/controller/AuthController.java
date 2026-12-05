package com.bynexlabs.bankingbackendmock.controller;

import com.bynexlabs.bankingbackendmock.DTO.auth.LoginRequest;
import com.bynexlabs.bankingbackendmock.DTO.auth.LoginResponse;
import com.bynexlabs.bankingbackendmock.DTO.auth.NewPassword;
import com.bynexlabs.bankingbackendmock.DTO.auth.PasswordResetCodeConfirm;
import com.bynexlabs.bankingbackendmock.DTO.auth.PasswordResetRequest;
import com.bynexlabs.bankingbackendmock.DTO.auth.RefreshRequest;
import com.bynexlabs.bankingbackendmock.DTO.auth.TokenResponse;
import com.bynexlabs.bankingbackendmock.service.AuthMockService;
import com.bynexlabs.bankingbackendmock.service.PasswordResetMockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Same paths and bodies as bankingbackend's AuthController (public). */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthMockService authService;
    private final PasswordResetMockService passwordResetService;

    @PostMapping("/v1/staff-login")
    public ResponseEntity<LoginResponse> staffAuthentication(@Valid @RequestBody LoginRequest loginRequest) {
        return ResponseEntity.ok(authService.staffLogin(loginRequest));
    }

    @PostMapping("/v1/collector-login")
    public ResponseEntity<LoginResponse> collectorAuthentication(@Valid @RequestBody LoginRequest loginRequest) {
        return ResponseEntity.ok(authService.collectorLogin(loginRequest));
    }

    @PostMapping("/v1/refresh-staff-token")
    public ResponseEntity<TokenResponse> refreshStaffToken(@Valid @RequestBody RefreshRequest refreshRequest) {
        return ResponseEntity.ok(authService.refreshStaffToken(refreshRequest));
    }

    @PostMapping("/v1/refresh-collector-token")
    public ResponseEntity<TokenResponse> refreshCollectorToken(@Valid @RequestBody RefreshRequest refreshRequest) {
        return ResponseEntity.ok(authService.refreshCollectorToken(refreshRequest));
    }

    @PostMapping("/v1/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest refreshRequest) {
        authService.logout(refreshRequest);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/v1/password-reset/request-code")
    public ResponseEntity<Map<String, String>> requestPasswordReset(@Valid @RequestBody PasswordResetRequest request) {
        passwordResetService.requestResetCode(request.getStaffId());
        return ResponseEntity.ok(Map.of("message", "A reset code has been sent via SMS."));
    }

    /** Returns the reset token as plain text, as bankingbackend does. */
    @PostMapping("/v1/password-reset/confirm-code")
    public ResponseEntity<String> confirmPasswordResetCode(@Valid @RequestBody PasswordResetCodeConfirm request) {
        return ResponseEntity.ok(passwordResetService.confirmResetCode(request.getStaffId(), request.getCode()));
    }

    @PutMapping("/v1/password-reset/new-password")
    public ResponseEntity<Void> saveNewPassword(@Valid @RequestBody NewPassword newPassword) {
        passwordResetService.saveNewPassword(newPassword);
        return ResponseEntity.ok().build();
    }
}
