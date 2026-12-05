package com.bynexlabs.bankingbackendmock.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 401 for a missing, expired or revoked access token, with the same "error" text as
 * bankingbackend, which the apps treat as "refresh, then sign in again".
 */
@Component
@RequiredArgsConstructor
public class CustomAuthEntryPoint implements AuthenticationEntryPoint {

    private static final int UNAUTHORIZED = 401;
    private static final String ERROR_TEXT = "Session expired. Login again";

    private final JsonErrorWriter errorWriter;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        errorWriter.write(request, response, UNAUTHORIZED, ERROR_TEXT, authException.getMessage(), null);
    }
}
