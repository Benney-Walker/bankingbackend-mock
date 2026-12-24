package com.bynexlabs.bankingbackendmock.store;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/** One refresh token of a session. usedAt is set once it has been swapped for a new one. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefreshTokenRecord {

    private String token;
    private UUID sessionId;
    private LocalDateTime usedAt;
    /** The token issued in its place, handed out again to a retry within the grace period. */
    private String replacedBy;
}
