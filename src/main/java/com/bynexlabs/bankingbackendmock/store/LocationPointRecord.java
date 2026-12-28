package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.LocationTrigger;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One location point from the collector app, held in memory. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LocationPointRecord {

    private String collectorStaffId;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private BigDecimal accuracyMeters;
    private Integer batteryPercent;
    private LocationTrigger trigger;
    private String paymentIdempotencyKey;
    private LocalDateTime recordedAt;
    private LocalDateTime receivedAt;
}
