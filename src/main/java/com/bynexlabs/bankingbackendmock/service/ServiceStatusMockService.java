package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.config.MockProperties;
import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.ServiceStatus;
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
import java.util.List;
import java.util.Map;

/**
 * Suspension by Bynex Labs. The status is shared with the fake company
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
    private static final long MAX_LIFETIME_SECONDS = 600;
    private static final int MAX_REASON_LENGTH = 500;
    private static final int PART_COUNT = 3;
    private static final String SYSTEM = null;

    private final MockDataStore store;
    private final MockProperties properties;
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

    /**
     * PUT /api/v1/provisioning/service-status. The audience must be this backend's address as the
     * company backend registered it: mock.company.backend-base-url, bankingbackend's PUBLIC_BASE_URL.
     */
    public ServiceStatus applyCommand(String command) {
        if (command == null || command.isBlank()) {
            throw new BadRequestException(ErrorCode.SERVICE_STATUS_COMMAND_REQUIRED, "command is required");
        }
        Map<String, Object> claims = verifiedClaims(command.trim());
        ServiceStatus status = parseStatus(claims.get("status"));
        String commandId = String.valueOf(claims.get("jti"));
        Object reason = claims.get("reason");
        return store.locked(() -> {
            if (!store.getUsedCommandIds().add(commandId)) {
                throw rejection();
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
            throw rejection();
        }
        try {
            Map<String, Object> header = readJson(parts[0]);
            if (!ALGORITHM.equals(header.get("alg"))) {
                throw rejection();
            }
            byte[] signingInput = (parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII);
            if (!signer.verify(signingInput, Base64Url.decode(parts[2]))) {
                throw rejection();
            }
            Map<String, Object> claims = readJson(parts[1]);
            requireClaims(claims);
            return claims;
        } catch (IllegalArgumentException | JacksonException e) {
            throw rejection();
        }
    }

    private void requireClaims(Map<String, Object> claims) {
        long now = clock.instant().getEpochSecond();
        boolean issuerAndType = ISSUER.equals(claims.get("iss")) && COMMAND_TYPE.equals(claims.get("type"));
        boolean timesValid = claims.get("exp") instanceof Number expiry && claims.get("iat") instanceof Number issued
                && expiry.longValue() + CLOCK_SKEW_SECONDS > now
                && issued.longValue() <= now + MAX_ISSUED_AHEAD_SECONDS
                && expiry.longValue() - issued.longValue() <= MAX_LIFETIME_SECONDS;
        boolean commandId = claims.get("jti") instanceof String jti && !jti.isBlank();
        boolean reasonFits = !(claims.get("reason") instanceof String reason) || reason.length() <= MAX_REASON_LENGTH;
        if (!issuerAndType || !timesValid || !commandId || !reasonFits || !addressedHere(claims.get("aud"))) {
            throw rejection();
        }
    }

    // A command meant for another credit union's backend can't be replayed against this one.
    private boolean addressedHere(Object audience) {
        String ownAddress = properties.company().backendBaseUrl();
        if (audience instanceof List<?> audiences) {
            return audiences.contains(ownAddress);
        }
        return ownAddress.equals(audience);
    }

    private static ServiceStatus parseStatus(Object value) {
        try {
            return ServiceStatus.valueOf(String.valueOf(value));
        } catch (IllegalArgumentException e) {
            throw rejection();
        }
    }

    // Always the same generic 401, as bankingbackend: the caller isn't told which check failed.
    private static UnauthorizedException rejection() {
        return new UnauthorizedException(ErrorCode.INVALID_SERVICE_STATUS_COMMAND, REJECTION_MESSAGE);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readJson(String part) {
        return jsonMapper.readValue(Base64Url.decodeToString(part), Map.class);
    }
}
