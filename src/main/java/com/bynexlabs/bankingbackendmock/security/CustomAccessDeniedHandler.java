package com.bynexlabs.bankingbackendmock.security;

import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** A role the URL rules don't allow: bankingbackend's 403 ACCESS_DENIED answer. */
@Component
@RequiredArgsConstructor
public class CustomAccessDeniedHandler implements AccessDeniedHandler {

    static final String ACCESS_DENIED_MESSAGE = "You do not have permission to perform this action";

    private final ErrorBodyFactory errorBodyFactory;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        errorBodyFactory.write(request, response, HttpStatus.FORBIDDEN, ACCESS_DENIED_MESSAGE,
                ErrorCode.ACCESS_DENIED);
    }
}
