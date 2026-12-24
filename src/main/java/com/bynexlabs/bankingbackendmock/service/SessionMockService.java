package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.config.MockProperties;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.exception.UnauthorizedException;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.RefreshTokenRecord;
import com.bynexlabs.bankingbackendmock.store.SessionRecord;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;

/**
 * Sessions as bankingbackend's SessionService runs them (owner decisions 2026-11-15): a refresh
 * token is swapped for a new one on every refresh; spending a swapped token again ends the whole
 * session, except a retry within 30 seconds (a lost response), which gets the same new token.
 * Call these methods inside the store's lock.
 */
@Service
public class SessionMockService {

    static final String INVALID = "Invalid or expired refresh token";
    private static final Duration RETRY_GRACE = Duration.ofSeconds(30);
    private static final int TOKEN_BYTES = 32;

    private final MockDataStore store;
    private final Clock clock;
    private final Duration sessionLifetime;
    private final SecureRandom random = new SecureRandom();

    public SessionMockService(MockDataStore store, Clock clock, MockProperties properties) {
        this.store = store;
        this.clock = clock;
        this.sessionLifetime = Duration.ofHours(properties.refreshTokenHours());
    }

    /** Starts a session and returns its first refresh token. deviceId is null for office staff. */
    public SessionStart start(String staffId, String deviceId) {
        SessionRecord session = SessionRecord.builder()
                .id(UUID.randomUUID())
                .staffId(staffId)
                .deviceId(deviceId)
                .expiresAt(LocalDateTime.now(clock).plus(sessionLifetime))
                .build();
        store.getSessions().put(session.getId(), session);
        return new SessionStart(session.getId(), newRefreshToken(session.getId()));
    }

    /** Swaps a refresh token. Throws 401 for anything unusable; the caller checks the staff member. */
    public SessionStart rotate(String refreshToken, String deviceId) {
        RefreshTokenRecord token = store.getRefreshTokens().get(refreshToken == null ? "" : refreshToken.trim());
        if (token == null) {
            throw new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN, INVALID);
        }
        SessionRecord session = store.getSessions().get(token.getSessionId());
        LocalDateTime now = LocalDateTime.now(clock);
        if (session == null || session.isEnded() || !session.getExpiresAt().isAfter(now)) {
            throw new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN, INVALID);
        }
        if (session.getDeviceId() != null && !session.getDeviceId().equals(trimmed(deviceId))) {
            throw new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN, INVALID);
        }
        if (token.getUsedAt() != null) {
            if (token.getUsedAt().plus(RETRY_GRACE).isAfter(now) && token.getReplacedBy() != null) {
                return new SessionStart(session.getId(), token.getReplacedBy());
            }
            // A swapped token used again: someone may have copied it, so the session ends.
            session.setEnded(true);
            throw new UnauthorizedException(ErrorCode.INVALID_REFRESH_TOKEN, INVALID);
        }
        String replacement = newRefreshToken(session.getId());
        token.setUsedAt(now);
        token.setReplacedBy(replacement);
        return new SessionStart(session.getId(), replacement);
    }

    public String staffIdOf(UUID sessionId) {
        return store.getSessions().get(sessionId).getStaffId();
    }

    /** Ends the device's session; unknown tokens are ignored so logout reveals nothing. */
    public void end(String refreshToken) {
        RefreshTokenRecord token = store.getRefreshTokens().get(refreshToken == null ? "" : refreshToken.trim());
        if (token != null && store.getSessions().containsKey(token.getSessionId())) {
            store.getSessions().get(token.getSessionId()).setEnded(true);
        }
    }

    /** Signs the staff member out everywhere (approval, reset, deactivation, role change, device release). */
    public void endAll(String staffId) {
        store.getSessions().values().stream()
                .filter(session -> session.getStaffId().equals(staffId))
                .forEach(session -> session.setEnded(true));
    }

    public boolean isActive(UUID sessionId) {
        SessionRecord session = store.getSessions().get(sessionId);
        return session != null && !session.isEnded() && session.getExpiresAt().isAfter(LocalDateTime.now(clock));
    }

    private String newRefreshToken(UUID sessionId) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        store.getRefreshTokens().put(token, RefreshTokenRecord.builder().token(token).sessionId(sessionId).build());
        return token;
    }

    private static String trimmed(String value) {
        return value == null ? null : value.trim();
    }
}
