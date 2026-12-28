package com.bynexlabs.bankingbackendmock.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** One clock for the whole mock, in the credit union's time zone like bankingbackend. */
@Configuration
public class ClockConfig {

    private static final String CREDIT_UNION_ZONE = "Africa/Accra";

    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of(CREDIT_UNION_ZONE));
    }
}
