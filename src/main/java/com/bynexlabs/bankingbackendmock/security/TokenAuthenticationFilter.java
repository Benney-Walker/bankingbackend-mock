package com.bynexlabs.bankingbackendmock.security;

import com.bynexlabs.bankingbackendmock.service.SessionMockService;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Reads the Bearer access token. Like bankingbackend's JwtAuthenticationFilter, the staff member
 * and their roles are looked up on every request, so deactivation, role changes and ended
 * sessions apply at once. A token that fails any check leaves the request unauthenticated.
 */
@Component
@RequiredArgsConstructor
public class TokenAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenService tokenService;
    private final SessionMockService sessionService;
    private final MockDataStore store;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            tokenService.readAccessToken(header.substring(BEARER_PREFIX.length()))
                    .flatMap(this::activeStaff)
                    .ifPresent(this::authenticate);
        }
        chain.doFilter(request, response);
    }

    private Optional<StaffRecord> activeStaff(AccessTokenClaims claims) {
        return store.locked(() -> {
            if (!sessionService.isActive(claims.sessionId())) {
                return Optional.<StaffRecord>empty();
            }
            return store.findStaff(claims.staffId()).filter(StaffRecord::isActive);
        });
    }

    private void authenticate(StaffRecord staff) {
        List<GrantedAuthority> authorities = staff.getRoles().stream()
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority(role.name()))
                .toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(staff.getStaffId(), null, authorities));
    }
}
