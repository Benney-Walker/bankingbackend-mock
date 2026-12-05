package com.bynexlabs.bankingbackendmock.service;

import java.util.UUID;

/** A session's ID and the refresh token just issued for it. */
public record SessionStart(UUID sessionId, String refreshToken) {
}
