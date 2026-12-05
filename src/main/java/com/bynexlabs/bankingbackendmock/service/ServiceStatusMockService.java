package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.enums.AuditAction;
import com.bynexlabs.bankingbackendmock.enums.AuditTargetType;
import com.bynexlabs.bankingbackendmock.enums.ServiceStatus;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.UnauthorizedException;
import com.bynexlabs.bankingbackendmock.security.Ed25519Signer;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.util.Base64Url;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;

/**
 * Suspension by Bynex Labs ("Company Backend doc" 4.2). The status is shared with the fake company
 * backend, so a suspended credit union shows as SUSPENDED in device status checks too.
 * Commands are checked as bankingbackend checks them (EdDSA, signature with the configured
 * public key, issuer, type, expiry, one use per jti), except the audience: the mock has no
 * public base URL of its own. POST /mock/v1/service-status switches it without a signed command.
 */
@Service
@RequiredArgsConstructor
public class ServiceStatusMockService {

    private static final String REJECTION_MESSAGE = "Invalid service status command";
    private static final String ISSUER = "bynexlabs";
    private static final String COMMAND_TYPE = "service-status";
    private static final String ALGORITHM = "EdDSA";
    private static final long CLOCK_SKEW_SECONDS = 60;
    private static final long MAX_ISSUED_AHEAD_SECONDS = 300;
    private static final int PART_COUNT = 3;
    private static final String SYSTEM = null;

    private final MockDataStore store;
    private final Ed25519Signer signer;
    private final JsonMapper jsonMapper;
    private final AuditMockService auditService;
    private final Clock clock;

    public boolean isSuspended() {
        return store.locked(() -> store.getServiceStatus() == ServiceStatus.SUSPENDED);
    }

    public ServiceStatus current() {
        return store.locked(store::getServiceStatus);
    }

    /** PUT /api/provisioning/v1/service-status. */
    public ServiceStatus applyCommand(String command) {
        if (command == null || command.isBlank()) {
            throw new BadRequestException("command is required");
        }
        Map<String, Object> claims = verifiedClaims(command.trim());
        ServiceStatus status = parseStatus(claims.get("status"));
        String commandId = String.valueOf(claims.get("jti"));
        Object reason = claims.get("reason");
        return store.locked(() -> {
            if (!store.getUsedCommandIds().add(commandId)) {
                throw new UnauthorizedException(REJECTION_MESSAGE);
            }
            return change(status, reason == null ? null : reason.toString(), "command " + commandId);
        });
    }

    /** POST /mock/v1/service-status: the same change without a signed command, for testing. */
    public ServiceStatus setStatus(ServiceStatus status, String reason) {
        return store.locked(() -> change(status, reason, "mock control endpoint"));
    }

    private ServiceStatus change(ServiceStatus status, String reason, String source) {
        if (store.getServiceStatus() != status) {
            store.setServiceStatus(status);
            AuditAction action = status == ServiceStatus.SUSPENDED
                    ? AuditAction.SERVICE_SUSPENDED : AuditAction.SERVICE_REACTIVATED;
            auditService.record(SYSTEM, action, AuditTargetType.SERVICE, "service-status",
                    "Reason: " + reason + "; from " + source);
        }
        return store.getServiceStatus();
    }

    private Map<String, Object> verifiedClaims(String command) {
        String[] parts = command.split("\\.");
        if (parts.length != PART_COUNT) {
            throw new UnauthorizedException(REJECTION_MESSAGE);
        }
        try {
            Map<String, Object> header = readJson(parts[0]);
            if (!ALGORITHM.equals(header.get("alg"))) {
                throw new UnauthorizedException(REJECTION_MESSAGE);
            }
            byte[] signingInput = (parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII);
            if (!signer.verify(signingInput, Base64Url.decode(parts[2]))) {
                throw new UnauthorizedException(REJECTION_MESSAGE);
            }
            Map<String, Object> claims = readJson(parts[1]);
            requireClaims(claims);
            return claims;
        } catch (IllegalArgumentException | JacksonException e) {
            throw new UnauthorizedException(REJECTION_MESSAGE);
        }
    }

    private void requireClaims(Map<String, Object> claims) {
        long now = clock.instant().getEpochSecond();
        boolean issuerAndType = ISSUER.equals(claims.get("iss")) && COMMAND_TYPE.equals(claims.get("type"));
        boolean timesValid = claims.get("exp") instanceof Number expiry && claims.get("iat") instanceof Number issued
                && expiry.longValue() + CLOCK_SKEW_SECONDS > now
                && issued.longValue() <= now + MAX_ISSUED_AHEAD_SECONDS;
        if (!issuerAndType || !timesValid || claims.get("jti") == null) {
            throw new UnauthorizedException(REJECTION_MESSAGE);
        }
    }

    private static ServiceStatus parseStatus(Object value) {
        try {
            return ServiceStatus.valueOf(String.valueOf(value));
        } catch (IllegalArgumentException e) {
            throw new UnauthorizedException(REJECTION_MESSAGE);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readJson(String part) {
        return jsonMapper.readValue(Base64Url.decodeToString(part), Map.class);
    }
}
