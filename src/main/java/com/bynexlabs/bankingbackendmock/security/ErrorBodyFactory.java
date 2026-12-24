package com.bynexlabs.bankingbackendmock.security;

import com.bynexlabs.bankingbackendmock.constant.CompanyErrorCode;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds bankingbackend's one error body: {@code { timestamp, status, error, message, path, code }}.
 * The timestamp is a UTC instant ending in "Z", as in bankingbackend; the clock is the mock's
 * Africa/Accra clock, whose instant is the same. Validation failures have no code.
 */
@Component
@RequiredArgsConstructor
public class ErrorBodyFactory {

    private static final String TIMESTAMP_FIELD = "timestamp";
    private static final String STATUS_FIELD = "status";
    private static final String ERROR_FIELD = "error";
    private static final String MESSAGE_FIELD = "message";
    private static final String PATH_FIELD = "path";
    private static final String CODE_FIELD = "code";

    private final JsonMapper jsonMapper;
    private final Clock clock;

    public Map<String, Object> create(HttpStatus status, Object message, String path) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(TIMESTAMP_FIELD, clock.instant().toString());
        body.put(STATUS_FIELD, status.value());
        body.put(ERROR_FIELD, status.getReasonPhrase());
        body.put(MESSAGE_FIELD, message);
        body.put(PATH_FIELD, path);
        return body;
    }

    public Map<String, Object> createWithCode(HttpStatus status, Object message, String path, ErrorCode code) {
        return withCode(create(status, message, path), code.name());
    }

    /** The fake company backend's errors, which use that backend's own codes. */
    public Map<String, Object> createWithCode(HttpStatus status, Object message, String path, CompanyErrorCode code) {
        return withCode(create(status, message, path), code.name());
    }

    /** Writes the error body straight to the response, for code that runs before any controller. */
    public void write(HttpServletRequest request, HttpServletResponse response,
                      HttpStatus status, String message, ErrorCode code) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(jsonMapper.writeValueAsString(
                createWithCode(status, message, request.getRequestURI(), code)));
    }

    private static Map<String, Object> withCode(Map<String, Object> body, String code) {
        body.put(CODE_FIELD, code);
        return body;
    }
}
