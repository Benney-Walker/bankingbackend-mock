package com.bynexlabs.bankingbackendmock.util;

import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/** Date parsing with bankingbackend's message. */
public final class Dates {

    private Dates() {
    }

    public static LocalDate parseDateOfBirth(String dateOfBirth) {
        try {
            return LocalDate.parse(dateOfBirth, DateTimeFormatter.ISO_DATE);
        } catch (DateTimeParseException | NullPointerException e) {
            throw new BadRequestException(ErrorCode.INVALID_DATE_OF_BIRTH, "Invalid date of birth; expected yyyy-MM-dd");
        }
    }
}
