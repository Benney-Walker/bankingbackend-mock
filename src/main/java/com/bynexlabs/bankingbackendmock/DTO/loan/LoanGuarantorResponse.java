package com.bynexlabs.bankingbackendmock.DTO.loan;

import java.util.UUID;

/** A member guaranteeing a loan application. */
public record LoanGuarantorResponse(UUID memberId, String name) {
}
