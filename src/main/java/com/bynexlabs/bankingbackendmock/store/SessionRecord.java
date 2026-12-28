package com.bynexlabs.bankingbackendmock.store;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * One signed-in device. Its refresh tokens rotate, but the session keeps its first expiry, as in
 * bankingbackend's SessionService. deviceId is set for collector sessions only.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SessionRecord {

    private UUID id;
    private String staffId;
    private String deviceId;
    private LocalDateTime expiresAt;
    private boolean ended;
}
