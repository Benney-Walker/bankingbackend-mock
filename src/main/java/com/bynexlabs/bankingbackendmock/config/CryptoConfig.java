package com.bynexlabs.bankingbackendmock.config;

import com.bynexlabs.bankingbackendmock.security.Ed25519Signer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The Ed25519 key the fake company backend signs device configs with. */
@Configuration
public class CryptoConfig {

    @Bean
    public Ed25519Signer configSigner(MockProperties properties) {
        MockCompanyProperties company = properties.company();
        return new Ed25519Signer(company.signingPrivateKey(), company.signingPublicKey());
    }
}
