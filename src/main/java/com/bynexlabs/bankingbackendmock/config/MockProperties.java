package com.bynexlabs.bankingbackendmock.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The mock's settings (mock.* in application.properties). All test values, none secret. */
@ConfigurationProperties("mock")
public record MockProperties(String staffPassword,
                             String passwordResetCode,
                             String jwtSecret,
                             int accessTokenMinutes,
                             int refreshTokenHours,
                             int resetTokenMinutes,
                             String provisioningApiKey,
                             String creditUnionName,
                             MockCompanyProperties company) {
}
