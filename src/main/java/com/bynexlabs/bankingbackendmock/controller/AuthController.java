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

/** Sign-in, refresh, logout and the three password reset steps, as bankingbackend's AuthController. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthMockService authService;
    private final PasswordResetMockService passwordResetService;

    @PostMapping("/staff/login")
    public ResponseEntity<LoginResponse> staffAuthentication(@Valid @RequestBody LoginRequest loginRequest) {
        return ResponseEntity.ok(authService.staffLogin(loginRequest));
    }

    @PostMapping("/collector/login")
    public ResponseEntity<LoginResponse> collectorAuthentication(@Valid @RequestBody LoginRequest loginRequest) {
        return ResponseEntity.ok(authService.collectorLogin(loginRequest));
    }

    @PostMapping("/staff/refresh")
    public ResponseEntity<TokenResponse> refreshStaffToken(@Valid @RequestBody RefreshRequest refreshRequest) {
        return ResponseEntity.ok(authService.refreshStaffToken(refreshRequest));
    }

    @PostMapping("/collector/refresh")
    public ResponseEntity<TokenResponse> refreshCollectorToken(@Valid @RequestBody RefreshRequest refreshRequest) {
        return ResponseEntity.ok(authService.refreshCollectorToken(refreshRequest));
    }

    /** Ends the device's session. Always 204, whether or not the token was known. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest refreshRequest) {
        authService.logout(refreshRequest);
        return ResponseEntity.noContent().build();
    }

    /** No SMS is sent: the code is always mock.password-reset-code (123456). */
    @PostMapping("/password-reset-codes")
    public ResponseEntity<Map<String, String>> requestPasswordReset(@Valid @RequestBody PasswordResetRequest request) {
        passwordResetService.requestResetCode(request.getStaffId());
        return ResponseEntity.ok(Map.of("message", "A reset code has been sent via SMS."));
    }

    /** Returns the reset token as plain text, as bankingbackend does. */
    @PostMapping("/password-reset-tokens")
    public ResponseEntity<String> confirmPasswordResetCode(@Valid @RequestBody PasswordResetCodeConfirm request) {
        return ResponseEntity.ok(passwordResetService.confirmResetCode(request.getStaffId(), request.getCode()));
    }

    @PutMapping("/password")
    public ResponseEntity<Void> saveNewPassword(@Valid @RequestBody NewPassword newPassword) {
        passwordResetService.saveNewPassword(newPassword);
        return ResponseEntity.ok().build();
    }
}
