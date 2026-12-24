package com.bynexlabs.bankingbackendmock.security;

import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** No token, or one that's expired or ended: bankingbackend's fixed 401 SIGN_IN_REQUIRED answer. */
@Component
@RequiredArgsConstructor
public class CustomAuthEntryPoint implements AuthenticationEntryPoint {

    // Fixed text, as in bankingbackend: the exception's own message could say why a token failed.
    static final String SIGN_IN_REQUIRED_MESSAGE = "Sign in required, or your session has expired";

    private final ErrorBodyFactory errorBodyFactory;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        errorBodyFactory.write(request, response, HttpStatus.UNAUTHORIZED, SIGN_IN_REQUIRED_MESSAGE,
                ErrorCode.SIGN_IN_REQUIRED);
    }
}
