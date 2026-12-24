package com.bynexlabs.bankingbackendmock.DTO.mock;

import com.bynexlabs.bankingbackendmock.constant.ServiceStatus;
import jakarta.validation.constraints.NotNull;

/** Mock only: suspend or reactivate the credit union without a signed command. */
public record MockServiceStatusRequest(@NotNull(message = "status is required (ACTIVE or SUSPENDED)") ServiceStatus status,
                                       String reason) {
}
