package com.bynexlabs.bankingbackendmock.security;

import com.bynexlabs.bankingbackendmock.config.MockProperties;
import com.bynexlabs.bankingbackendmock.util.Base64Url;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * HS256 JWTs signed with the JDK, told apart by a type claim like bankingbackend's JwtUtility:
 * access tokens (the collector app checks they look like a JWT), password reset tokens, and the
 * fake company backend's device registration tokens.
 */
@Component
public class TokenService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String HEADER_JSON = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
    private static final String TYPE_CLAIM = "type";
    private static final String ACCESS = "access";
    private static final String RESET = "reset";
    private static final String REGISTRATION = "registration";
    private static final String SESSION_CLAIM = "sid";
    private static final int PART_COUNT = 3;
    private static final Duration REGISTRATION_LIFETIME = Duration.ofMinutes(10);

    private final JsonMapper jsonMapper;
    private final Clock clock;
    private final byte[] secret;
    private final Duration accessLifetime;
    private final Duration resetLifetime;

    public TokenService(JsonMapper jsonMapper, Clock clock, MockProperties properties) {
        this.jsonMapper = jsonMapper;
        this.clock = clock;
        this.secret = properties.jwtSecret().getBytes(StandardCharsets.UTF_8);
        this.accessLifetime = Duration.ofMinutes(properties.accessTokenMinutes());
        this.resetLifetime = Duration.ofMinutes(properties.resetTokenMinutes());
    }

    public String accessToken(String staffId, List<String> roles, UUID sessionId) {
        Map<String, Object> claims = baseClaims(staffId, ACCESS, accessLifetime);
        claims.put("roles", roles);
        claims.put(SESSION_CLAIM, sessionId.toString());
        return sign(claims);
    }

    public String resetToken(String staffId) {
        return sign(baseClaims(staffId, RESET, resetLifetime));
    }

    /** Fake company backend: carries the app ID, device ID and platform for 10 minutes. */
    public String registrationToken(UUID appId, String deviceId, String platform) {
        Map<String, Object> claims = baseClaims(appId.toString(), REGISTRATION, REGISTRATION_LIFETIME);
        claims.put("deviceId", deviceId);
        claims.put("platform", platform);
        return sign(claims);
    }

    public long registrationLifetimeSeconds() {
        return REGISTRATION_LIFETIME.toSeconds();
    }

    public Optional<AccessTokenClaims> readAccessToken(String token) {
        return verified(token, ACCESS).flatMap(claims -> {
            try {
                return Optional.of(new AccessTokenClaims((String) claims.get("sub"),
                        UUID.fromString((String) claims.get(SESSION_CLAIM))));
            } catch (ClassCastException | IllegalArgumentException | NullPointerException e) {
                return Optional.empty();
            }
        });
    }

    /** The staff ID in a valid reset token. */
    public Optional<String> readResetToken(String token) {
        return verified(token, RESET).map(claims -> (String) claims.get("sub"));
    }

    /** The claims of a valid registration token (sub is the app ID). */
    public Optional<Map<String, Object>> readRegistrationToken(String token) {
        return verified(token, REGISTRATION);
    }

    private Map<String, Object> baseClaims(String subject, String type, Duration lifetime) {
        long now = clock.instant().getEpochSecond();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", subject);
        claims.put(TYPE_CLAIM, type);
        claims.put("iat", now);
        claims.put("exp", now + lifetime.toSeconds());
        return claims;
    }

    private String sign(Map<String, Object> claims) {
        String signingInput = Base64Url.encode(HEADER_JSON) + "." + Base64Url.encode(jsonMapper.writeValueAsString(claims));
        return signingInput + "." + Base64Url.encode(hmac(signingInput));
    }

    // Checks the signature, the expiry and the type. Anything malformed is simply not valid.
    private Optional<Map<String, Object>> verified(String token, String expectedType) {
        if (token == null) {
            return Optional.empty();
        }
        String[] parts = token.trim().split("\\.");
        if (parts.length != PART_COUNT) {
            return Optional.empty();
        }
        try {
            byte[] expected = hmac(parts[0] + "." + parts[1]);
            if (!MessageDigest.isEqual(expected, Base64Url.decode(parts[2]))) {
                return Optional.empty();
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> claims = jsonMapper.readValue(Base64Url.decodeToString(parts[1]), Map.class);
            Object expiry = claims.get("exp");
            boolean expired = !(expiry instanceof Number number) || number.longValue() <= clock.instant().getEpochSecond();
            if (expired || !expectedType.equals(claims.get(TYPE_CLAIM))) {
                return Optional.empty();
            }
            return Optional.of(claims);
        } catch (IllegalArgumentException | JacksonException e) {
            return Optional.empty();
        }
    }

    private byte[] hmac(String signingInput) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            return mac.doFinal(signingInput.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        }
    }
}
