package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.enums.DevicePlatform;
import com.bynexlabs.bankingbackendmock.enums.DeviceTieStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/** Fake company backend: a phone or computer set up for the mock's credit union. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeviceTieRecord {

    private UUID id;
    private UUID appId;
    private String deviceId;
    private DevicePlatform platform;
    private DeviceTieStatus status;
    private LocalDateTime activatedAt;
    private LocalDateTime lastSeenAt;
    private LocalDateTime releasedAt;
}
