package com.bynexlabs.bankingbackendmock.util;

import com.bynexlabs.bankingbackendmock.exception.BadRequestException;

import java.util.regex.Pattern;

/** Phone numbers are 10 digits starting with 0, as bankingbackend's PhoneNumberRules require. */
public final class PhoneNumbers {

    private static final Pattern LOCAL_FORMAT = Pattern.compile("0\\d{9}");

    private PhoneNumbers() {
    }

    public static void requireLocalFormat(String phoneNumber) {
        if (phoneNumber == null || !LOCAL_FORMAT.matcher(phoneNumber).matches()) {
            throw new BadRequestException("Invalid phone number");
        }
    }
}
