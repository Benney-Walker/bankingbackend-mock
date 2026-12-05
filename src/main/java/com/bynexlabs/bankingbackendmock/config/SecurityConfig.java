package com.bynexlabs.bankingbackendmock.config;

import com.bynexlabs.bankingbackendmock.enums.Roles;
import com.bynexlabs.bankingbackendmock.security.CustomAccessDeniedHandler;
import com.bynexlabs.bankingbackendmock.security.CustomAuthEntryPoint;
import com.bynexlabs.bankingbackendmock.security.JsonErrorWriter;
import com.bynexlabs.bankingbackendmock.security.TokenAuthenticationFilter;
import com.bynexlabs.bankingbackendmock.service.ServiceStatusMockService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.List;

/**
 * The same URL rules as bankingbackend's SecurityConfig, in the same order, so a role that is
 * refused there is refused here. Added for the mock: the fake company backend
 * (/api/v1/provisioning/**) and the mock's control endpoints (/mock/**) are open, as they stand
 * for servers the apps reach without a staff token.
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String ADMINISTRATOR = Roles.ADMINISTRATOR.name();
    private static final String AGENT = Roles.AGENT.name();
    private static final String COLLECTOR = Roles.COLLECTOR.name();

    private final TokenAuthenticationFilter tokenAuthenticationFilter;
    private final CustomAccessDeniedHandler accessDeniedHandler;
    private final CustomAuthEntryPoint authEntryPoint;
    private final ServiceStatusMockService serviceStatusService;
    private final JsonErrorWriter errorWriter;

    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers("/api/provisioning/**").permitAll()
                        .requestMatchers("/api/v1/provisioning/**").permitAll()
                        .requestMatchers("/mock/**").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers("/actuator/**").hasAuthority(ADMINISTRATOR)
                        .requestMatchers("/api/admin/**").hasAuthority(ADMINISTRATOR)
                        .requestMatchers("/api/member/**").hasAnyAuthority(ADMINISTRATOR, AGENT)
                        .requestMatchers("/api/branch/**").hasAnyAuthority(ADMINISTRATOR, AGENT)
                        // Must come before /api/staff/**, which would otherwise match first.
                        .requestMatchers("/api/staff/v1/add-staff").hasAuthority(ADMINISTRATOR)
                        .requestMatchers("/api/staff/**").hasAnyAuthority(AGENT, ADMINISTRATOR)
                        .requestMatchers("/api/transaction/**").hasAnyAuthority(ADMINISTRATOR, AGENT)
                        .requestMatchers("/api/loan/**").hasAnyAuthority(ADMINISTRATOR, AGENT)
                        .requestMatchers("/api/report/**").hasAnyAuthority(ADMINISTRATOR, AGENT)
                        .requestMatchers("/api/collector/**").hasAuthority(COLLECTOR)
                        .anyRequest().authenticated()
                )
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Suspension is checked before any token, right after CORS, as in bankingbackend.
                .addFilterAfter(new ServiceSuspensionFilter(serviceStatusService, errorWriter), CorsFilter.class)
                .addFilterBefore(tokenAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(exceptions -> exceptions
                        .accessDeniedHandler(accessDeniedHandler)
                        .authenticationEntryPoint(authEntryPoint));
        return http.build();
    }

    private CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
