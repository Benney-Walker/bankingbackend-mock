package com.bynexlabs.bankingbackendmock;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/**
 * A stand-in for bankingbackend that keeps everything in memory. It answers the same endpoints
 * with the same shapes so the Cash Client apps can be tested without PostgreSQL, RabbitMQ or any
 * outside service. Restarting it brings back the seeded data.
 */
// Sign-in is the mock's own (AuthMockService), so Spring's generated default user isn't wanted.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class BankingbackendMockApplication {

    public static void main(String[] args) {
        SpringApplication.run(BankingbackendMockApplication.class, args);
    }
}
