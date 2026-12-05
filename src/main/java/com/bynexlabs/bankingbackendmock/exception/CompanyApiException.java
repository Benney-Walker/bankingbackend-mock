package com.bynexlabs.bankingbackendmock.exception;

import org.springframework.http.HttpStatus;

/**
 * An error from the fake company backend, which always names a code (e.g. INVALID_SETUP_CODE),
 * as "Company Backend doc" 3.3 and 3.8 describe. Same body shape as every other error.
 */
public class CompanyApiException extends ApiException {

    public CompanyApiException(HttpStatus status, String message, String code) {
        super(status, message, code);
    }
}
