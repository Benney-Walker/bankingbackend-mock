package com.bynexlabs.bankingbackendmock.config;

import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.controller.CompanyDevicesController;
import com.bynexlabs.bankingbackendmock.security.CustomAccessDeniedHandler;
import com.bynexlabs.bankingbackendmock.security.CustomAuthEntryPoint;
import com.bynexlabs.bankingbackendmock.security.ErrorBodyFactory;
import com.bynexlabs.bankingbackendmock.security.TokenAuthenticationFilter;
import com.bynexlabs.bankingbackendmock.service.ServiceStatusMockService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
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

    private static final String MANAGER = Roles.MANAGER.name();
    private static final String AGENT = Roles.AGENT.name();
    private static final String COLLECTOR = Roles.COLLECTOR.name();

    private final TokenAuthenticationFilter tokenAuthenticationFilter;
    private final CustomAccessDeniedHandler accessDeniedHandler;
    private final CustomAuthEntryPoint authEntryPoint;
    private final ServiceStatusMockService serviceStatusService;
    private final ErrorBodyFactory errorBodyFactory;

    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers("/api/v1/provisioning/**").permitAll()
                        // The fake company backend and the mock's control endpoints stand for other
                        // servers, which the apps call before anyone signs in.
                        .requestMatchers(CompanyDevicesController.PATHS).permitAll()
                        .requestMatchers("/mock/**").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers("/actuator/**").hasAuthority(MANAGER)
                        // From here on, bankingbackend's rules as on master ab8a7f1.
                        .requestMatchers("/api/v1/collectors/me/**").hasAuthority(COLLECTOR)
                        .requestMatchers(HttpMethod.POST, "/api/v1/branches").hasAuthority(MANAGER)
                        .requestMatchers(HttpMethod.POST, "/api/v1/staff").hasAuthority(MANAGER)
                        .requestMatchers(HttpMethod.PUT, "/api/v1/staff/*").hasAuthority(MANAGER)
                        .requestMatchers(HttpMethod.PUT, "/api/v1/staff/*/roles").hasAuthority(MANAGER)
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/staff/*/status").hasAuthority(MANAGER)
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/staff/*/lock").hasAuthority(MANAGER)
                        .requestMatchers(HttpMethod.PUT, "/api/v1/members/*").hasAuthority(MANAGER)
                        .requestMatchers("/api/v1/member-update-requests/**").hasAuthority(MANAGER)
                        .requestMatchers(HttpMethod.POST, "/api/v1/loan-products").hasAuthority(MANAGER)
                        .requestMatchers(HttpMethod.PUT, "/api/v1/loan-products/*").hasAuthority(MANAGER)
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/loan-applications/*/status").hasAuthority(MANAGER)
                        .requestMatchers("/api/v1/audit-log-entries/**").hasAuthority(MANAGER)
                        .requestMatchers("/api/v1/ledger/**").hasAuthority(MANAGER)
                        .requestMatchers(HttpMethod.PUT, "/api/v1/financial-settings").hasAuthority(MANAGER)
                        .requestMatchers("/api/v1/**").hasAnyAuthority(MANAGER, AGENT)
                        .anyRequest().authenticated()
                )
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Suspension is checked before any token, right after CORS, as in bankingbackend.
                .addFilterAfter(new ServiceSuspensionFilter(serviceStatusService, errorBodyFactory), CorsFilter.class)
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
