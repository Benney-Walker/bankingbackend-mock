package com.bynexlabs.bankingbackendmock.DTO.servicestatus;

import com.bynexlabs.bankingbackendmock.constant.ServiceStatus;

/** The status now in force, after a command was applied. */
public record ServiceStatusResponse(ServiceStatus status) {
}
