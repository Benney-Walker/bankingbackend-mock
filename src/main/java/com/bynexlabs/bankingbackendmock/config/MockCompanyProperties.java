package com.bynexlabs.bankingbackendmock.config;

import java.util.UUID;

/** Settings for the fake company backend (mock.company.*): the one credit union it knows. */
public record MockCompanyProperties(UUID creditUnionId,
                                    String setupCode,
                                    String backendBaseUrl,
                                    String passwordResetUrl,
                                    String keyId,
                                    String signingPrivateKey,
                                    String signingPublicKey) {
}
