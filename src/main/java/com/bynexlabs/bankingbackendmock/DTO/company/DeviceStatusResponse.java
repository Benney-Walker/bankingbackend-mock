package com.bynexlabs.bankingbackendmock.DTO.company;

import com.bynexlabs.bankingbackendmock.enums.DeviceAccessStatus;

/** ACTIVE, RELEASED or SUSPENDED; updatedConfig is set when the name or address changed. */
public record DeviceStatusResponse(DeviceAccessStatus status, String updatedConfig) {
}
