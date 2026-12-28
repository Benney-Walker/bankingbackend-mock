package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.company.ConfigPublicKeyResponse;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceActivateRequest;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceConfigResponse;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceRegisterRequest;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceRegisterResponse;
import com.bynexlabs.bankingbackendmock.DTO.company.DeviceStatusResponse;
import com.bynexlabs.bankingbackendmock.config.MockCompanyProperties;
import com.bynexlabs.bankingbackendmock.config.MockProperties;
import com.bynexlabs.bankingbackendmock.constant.CompanyErrorCode;
import com.bynexlabs.bankingbackendmock.constant.DeviceAccessStatus;
import com.bynexlabs.bankingbackendmock.constant.DevicePlatform;
import com.bynexlabs.bankingbackendmock.constant.DeviceTieStatus;
import com.bynexlabs.bankingbackendmock.constant.ServiceStatus;
import com.bynexlabs.bankingbackendmock.exception.CompanyApiException;
import com.bynexlabs.bankingbackendmock.security.Ed25519Signer;
import com.bynexlabs.bankingbackendmock.security.TokenService;
import com.bynexlabs.bankingbackendmock.store.DeviceTieRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.util.Base64Url;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * A stand-in for the Bynex Labs company backend's app API (BrandSite PR #1), so the
 * apps' setup-code flow can be tested end to end. It knows one credit union (this mock) and signs
 * configs with the mock's Ed25519 test key. DEVICE_ALREADY_TIED can't happen with one credit union.
 */
@Service
@RequiredArgsConstructor
public class CompanyProvisioningMockService {

    private static final String ISSUER = "bynexlabs";
    private static final String ALGORITHM = "EdDSA";
    private static final int CONFIG_VERSION = 1;
    private static final int PART_COUNT = 3;
    private static final String KEY_ALGORITHM = "Ed25519";
    private static final String INVALID_TOKEN_MESSAGE = "Registration token is invalid or expired. Start setup again";
    private static final String INVALID_SETUP_CODE_MESSAGE = "Setup code is not valid";
    private static final String INACTIVE_MESSAGE = "This credit union is not active. Contact Bynex Labs";
    private static final String INVALID_CONFIG_MESSAGE = "Config signature is not valid";

    private final MockDataStore store;
    private final MockProperties properties;
    private final TokenService tokenService;
    private final Ed25519Signer signer;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    /** Nothing is saved: the token carries the IDs for 10 minutes. */
    public DeviceRegisterResponse register(DeviceRegisterRequest request) {
        String token = tokenService.registrationToken(UUID.fromString(request.appId()), request.deviceId().trim(),
                request.deviceName().trim(), request.platform().name());
        return new DeviceRegisterResponse(token);
    }

    public DeviceConfigResponse activate(DeviceActivateRequest request) {
        Map<String, Object> claims = tokenService.readRegistrationToken(request.registrationToken())
                .orElseThrow(() -> new CompanyApiException(HttpStatus.UNAUTHORIZED,
                        CompanyErrorCode.INVALID_REGISTRATION_TOKEN, INVALID_TOKEN_MESSAGE));
        if (!normalised(request.setupCode()).equals(normalised(company().setupCode()))) {
            throw new CompanyApiException(HttpStatus.BAD_REQUEST, CompanyErrorCode.INVALID_SETUP_CODE,
                    INVALID_SETUP_CODE_MESSAGE);
        }
        UUID appId = UUID.fromString((String) claims.get("sub"));
        String deviceId = (String) claims.get("deviceId");
        String deviceName = (String) claims.get("deviceName");
        DevicePlatform platform = DevicePlatform.valueOf((String) claims.get("platform"));
        return store.locked(() -> {
            if (store.getServiceStatus() == ServiceStatus.SUSPENDED) {
                throw new CompanyApiException(HttpStatus.FORBIDDEN, CompanyErrorCode.CREDIT_UNION_INACTIVE,
                        INACTIVE_MESSAGE);
            }
            // Same device and same credit union (a reinstall): the tie moves to the new app ID.
            DeviceTieRecord tie = activeTie(platform, deviceId)
                    .orElseGet(() -> newTie(platform, deviceId, deviceName));
            tie.setAppId(appId);
            tie.setLastSeenAt(LocalDateTime.now(clock));
            return new DeviceConfigResponse(signedConfig(tie));
        });
    }

    public DeviceStatusResponse status(String config) {
        Map<String, Object> claims = verifiedConfig(config.trim());
        return store.locked(() -> {
            // A config for a tie the company backend has no record of (after POST /mock/v1/reset)
            // is refused, as there; released comes before suspended, as there.
            DeviceTieRecord tie = store.getDeviceTies().get(UUID.fromString(String.valueOf(claims.get("sub"))));
            if (tie == null) {
                throw invalidConfig();
            }
            boolean current = tie.getStatus() == DeviceTieStatus.ACTIVE
                    && tie.getAppId().toString().equals(claims.get("appId"));
            if (!current) {
                return new DeviceStatusResponse(DeviceAccessStatus.RELEASED, null);
            }
            tie.setLastSeenAt(LocalDateTime.now(clock));
            if (store.getServiceStatus() == ServiceStatus.SUSPENDED) {
                return new DeviceStatusResponse(DeviceAccessStatus.SUSPENDED, null);
            }
            boolean changed = !Objects.equals(claims.get("creditUnionName"), properties.creditUnionName())
                    || !Objects.equals(claims.get("backendBaseUrl"), company().backendBaseUrl())
                    || !Objects.equals(claims.get("passwordResetUrl"), passwordResetUrl());
            return new DeviceStatusResponse(DeviceAccessStatus.ACTIVE, changed ? signedConfig(tie) : null);
        });
    }

    public ConfigPublicKeyResponse publicKey() {
        return new ConfigPublicKeyResponse(company().keyId(), KEY_ALGORITHM, signer.publicKeyX509Base64(),
                signer.publicKeyRawBase64());
    }

    /** POST /mock/v1/devices/{deviceId}/release: what a Bynex Labs admin's release does. Returns how many. */
    public int release(String deviceId) {
        return store.locked(() -> {
            List<DeviceTieRecord> ties = store.getDeviceTies().values().stream()
                    .filter(tie -> tie.getDeviceId().equals(deviceId) && tie.getStatus() == DeviceTieStatus.ACTIVE)
                    .toList();
            LocalDateTime now = LocalDateTime.now(clock);
            ties.forEach(tie -> {
                tie.setStatus(DeviceTieStatus.RELEASED);
                tie.setReleasedAt(now);
            });
            return ties.size();
        });
    }

    private Optional<DeviceTieRecord> activeTie(DevicePlatform platform, String deviceId) {
        return store.getDeviceTies().values().stream()
                .filter(tie -> tie.getPlatform() == platform && tie.getDeviceId().equals(deviceId)
                        && tie.getStatus() == DeviceTieStatus.ACTIVE)
                .findFirst();
    }

    private DeviceTieRecord newTie(DevicePlatform platform, String deviceId, String deviceName) {
        DeviceTieRecord tie = DeviceTieRecord.builder()
                .id(UUID.randomUUID())
                .deviceId(deviceId)
                .deviceName(deviceName)
                .activatedAt(LocalDateTime.now(clock))
                .platform(platform)
                .status(DeviceTieStatus.ACTIVE)
                .build();
        store.getDeviceTies().put(tie.getId(), tie);
        return tie;
    }

    private String signedConfig(DeviceTieRecord tie) {
        Map<String, Object> header = new LinkedHashMap<>();
        header.put("kid", company().keyId());
        header.put("alg", ALGORITHM);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("iss", ISSUER);
        payload.put("sub", tie.getId().toString());
        payload.put("appId", tie.getAppId().toString());
        payload.put("deviceId", tie.getDeviceId());
        payload.put("platform", tie.getPlatform().name());
        payload.put("creditUnionId", company().creditUnionId().toString());
        payload.put("creditUnionName", properties.creditUnionName());
        payload.put("backendBaseUrl", company().backendBaseUrl());
        // Left out when blank, as the company backend leaves it out for a credit union with no
        // address yet; an optional claim, so configVersion stays 1.
        if (passwordResetUrl() != null) {
            payload.put("passwordResetUrl", passwordResetUrl());
        }
        payload.put("configVersion", CONFIG_VERSION);
        payload.put("iat", clock.instant().getEpochSecond());
        String signingInput = Base64Url.encode(jsonMapper.writeValueAsString(header)) + "."
                + Base64Url.encode(jsonMapper.writeValueAsString(payload));
        byte[] signature = signer.sign(signingInput.getBytes(StandardCharsets.US_ASCII));
        return signingInput + "." + Base64Url.encode(signature);
    }

    private String passwordResetUrl() {
        String address = company().passwordResetUrl();
        return address == null || address.isBlank() ? null : address;
    }

    // A config that wasn't signed with the mock's key, or isn't a version-1 Bynex config, is refused.
    @SuppressWarnings("unchecked")
    private Map<String, Object> verifiedConfig(String config) {
        String[] parts = config.split("\\.");
        try {
            if (parts.length != PART_COUNT) {
                throw invalidConfig();
            }
            Map<String, Object> header = jsonMapper.readValue(Base64Url.decodeToString(parts[0]), Map.class);
            byte[] signingInput = (parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII);
            if (!ALGORITHM.equals(header.get("alg")) || !signer.verify(signingInput, Base64Url.decode(parts[2]))) {
                throw invalidConfig();
            }
            Map<String, Object> claims = jsonMapper.readValue(Base64Url.decodeToString(parts[1]), Map.class);
            boolean bynexConfig = ISSUER.equals(claims.get("iss"))
                    && claims.get("configVersion") instanceof Number version && version.intValue() == CONFIG_VERSION;
            if (!bynexConfig) {
                throw invalidConfig();
            }
            UUID.fromString(String.valueOf(claims.get("sub")));
            return claims;
        } catch (IllegalArgumentException | JacksonException e) {
            throw invalidConfig();
        }
    }

    private static CompanyApiException invalidConfig() {
        return new CompanyApiException(HttpStatus.UNAUTHORIZED, CompanyErrorCode.INVALID_CONFIG,
                INVALID_CONFIG_MESSAGE);
    }

    private static String normalised(String setupCode) {
        return setupCode.replaceAll("[\\s-]", "").toUpperCase(Locale.ENGLISH);
    }

    private MockCompanyProperties company() {
        return properties.company();
    }
}
