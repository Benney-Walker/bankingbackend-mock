package com.bynexlabs.bankingbackendmock.exception;

import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import org.springframework.http.HttpStatus;

public class InternalServerError extends ApiException {
    public InternalServerError(ErrorCode code, String message) {
        super(HttpStatus.INTERNAL_SERVER_ERROR, code, message);
    }
}
