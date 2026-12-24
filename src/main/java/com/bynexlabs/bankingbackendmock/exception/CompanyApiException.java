package com.bynexlabs.bankingbackendmock.exception;

import com.bynexlabs.bankingbackendmock.constant.CompanyErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * An error from the fake company backend. It names one of that backend's codes, so it isn't an
 * ApiException, whose codes are bankingbackend's. Same body shape as every other error.
 */
@Getter
public class CompanyApiException extends RuntimeException {

    private final HttpStatus status;
    private final CompanyErrorCode code;

    public CompanyApiException(HttpStatus status, CompanyErrorCode code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
}
