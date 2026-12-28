package com.bynexlabs.bankingbackendmock.DTO.mock;

import java.util.List;

/** Mock only: what a tester needs to sign in and set a phone up, at a glance. */
public record MockInfoResponse(String creditUnionName,
                               String serviceStatus,
                               String staffPassword,
                               String passwordResetCode,
                               List<MockStaffLogin> staff,
                               String setupCode,
                               String configBackendBaseUrl,
                               String configKeyId,
                               String configPublicKeyRawBase64,
                               int devicesSetUp,
                               int members,
                               int transactions) {
}
