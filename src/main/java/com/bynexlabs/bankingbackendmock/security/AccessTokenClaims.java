package com.bynexlabs.bankingbackendmock.security;

import java.util.UUID;

/** What a valid access token says: who it is and which session it belongs to. */
public record AccessTokenClaims(String staffId, UUID sessionId) {
}
