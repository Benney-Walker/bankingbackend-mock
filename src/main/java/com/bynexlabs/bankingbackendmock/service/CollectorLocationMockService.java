package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.location.LocationBatchRequest;
import com.bynexlabs.bankingbackendmock.DTO.location.LocationBatchResponse;
import com.bynexlabs.bankingbackendmock.DTO.location.LocationPointPayment;
import com.bynexlabs.bankingbackendmock.DTO.location.LocationPointRequest;
import com.bynexlabs.bankingbackendmock.DTO.location.LocationPointResponse;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.LocationTrigger;
import com.bynexlabs.bankingbackendmock.constant.TransactionChannel;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.exception.ForbiddenException;
import com.bynexlabs.bankingbackendmock.exception.ResourceNotFoundException;
import com.bynexlabs.bankingbackendmock.store.LocationPointRecord;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import com.bynexlabs.bankingbackendmock.store.TransactionRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Collector location points (owner decisions 2026-11-23): the app sends batches of up to 500;
 * a point sent again is stored once; a payment needs a point within 15 minutes of its createdAt;
 * the office sees a collector's day trail with the payments on it.
 */
@Service
@RequiredArgsConstructor
public class CollectorLocationMockService {

    private static final Duration RECENT = Duration.ofMinutes(15);
    private static final Duration DEVICE_CLOCK_TOLERANCE = Duration.ofMinutes(5);

    private final MockDataStore store;
    private final ResponseMapper mapper;
    private final Clock clock;

    public LocationBatchResponse record(LocationBatchRequest batch, StaffRecord collector) {
        LocalDateTime now = LocalDateTime.now(clock);
        batch.getPoints().forEach(point -> requireValidPoint(point, now));
        return store.locked(() -> {
            int stored = 0;
            for (LocationPointRequest point : batch.getPoints()) {
                if (!alreadyStored(collector.getStaffId(), point)) {
                    store.getLocationPoints().add(toRecord(collector.getStaffId(), point, now));
                    stored++;
                }
            }
            return new LocationBatchResponse(stored, batch.getPoints().size() - stored);
        });
    }

    /** Called before a new payment is saved, inside the store's lock. */
    public void requireRecentLocation(StaffRecord collector, LocalDateTime paymentCreatedAt) {
        LocalDateTime earliest = paymentCreatedAt.minus(RECENT);
        LocalDateTime latest = paymentCreatedAt.plus(RECENT);
        boolean found = store.getLocationPoints().stream()
                .anyMatch(point -> point.getCollectorStaffId().equals(collector.getStaffId())
                        && !point.getRecordedAt().isBefore(earliest) && !point.getRecordedAt().isAfter(latest));
        if (!found) {
            throw new ConflictException(ErrorCode.LOCATION_MISSING, "No location was recorded within 15 minutes of this payment. "
                    + "Turn on location and send the phone's location points first");
        }
    }

    /** A collector's points for one day (default today), in time order, with their payments. */
    public List<LocationPointResponse> trail(String collectorStaffId, LocalDate date, StaffRecord viewer,
                                             boolean viewerIsAdmin) {
        LocalDate day = date == null ? LocalDate.now(clock) : date;
        return store.locked(() -> {
            StaffRecord collector = store.findStaff(collectorStaffId).filter(StaffRecord::isCollector)
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.COLLECTOR_NOT_FOUND, "Collector not found"));
            if (!viewerIsAdmin && !Objects.equals(collector.getBranchId(), viewer.getBranchId())) {
                throw new ForbiddenException(ErrorCode.COLLECTOR_NOT_IN_YOUR_BRANCH, "This collector is from another branch");
            }
            return store.getLocationPoints().stream()
                    .filter(point -> point.getCollectorStaffId().equals(collector.getStaffId())
                            && point.getRecordedAt().toLocalDate().equals(day))
                    .sorted(Comparator.comparing(LocationPointRecord::getRecordedAt))
                    .map(point -> toResponse(point, collector.getStaffId()))
                    .toList();
        });
    }

    private static void requireValidPoint(LocationPointRequest point, LocalDateTime now) {
        boolean hasKey = point.getPaymentIdempotencyKey() != null && !point.getPaymentIdempotencyKey().isBlank();
        if (point.getTrigger() == LocationTrigger.PAYMENT && !hasKey) {
            throw new BadRequestException(ErrorCode.PAYMENT_KEY_REQUIRED, "A PAYMENT point needs the payment's paymentIdempotencyKey");
        }
        if (point.getTrigger() != LocationTrigger.PAYMENT && hasKey) {
            throw new BadRequestException(ErrorCode.PAYMENT_KEY_NOT_ALLOWED, "Only a PAYMENT point carries a paymentIdempotencyKey");
        }
        if (point.getRecordedAt().isAfter(now.plus(DEVICE_CLOCK_TOLERANCE))) {
            throw new BadRequestException(ErrorCode.RECORDED_AT_IN_FUTURE, "recordedAt can't be in the future");
        }
    }

    private boolean alreadyStored(String collectorStaffId, LocationPointRequest point) {
        return store.getLocationPoints().stream().anyMatch(existing ->
                existing.getCollectorStaffId().equals(collectorStaffId)
                        && existing.getRecordedAt().equals(point.getRecordedAt())
                        && existing.getTrigger() == point.getTrigger()
                        && Objects.equals(existing.getPaymentIdempotencyKey(), trimmedKey(point)));
    }

    private static LocationPointRecord toRecord(String collectorStaffId, LocationPointRequest point, LocalDateTime now) {
        return LocationPointRecord.builder()
                .collectorStaffId(collectorStaffId)
                .latitude(point.getLatitude())
                .longitude(point.getLongitude())
                .accuracyMeters(point.getAccuracyMeters())
                .batteryPercent(point.getBatteryPercent())
                .trigger(point.getTrigger())
                .paymentIdempotencyKey(trimmedKey(point))
                .recordedAt(point.getRecordedAt())
                .receivedAt(now)
                .build();
    }

    private static String trimmedKey(LocationPointRequest point) {
        return point.getPaymentIdempotencyKey() == null || point.getPaymentIdempotencyKey().isBlank()
                ? null : point.getPaymentIdempotencyKey().trim();
    }

    // A PAYMENT point shows its payment once the payment has reached the backend.
    private LocationPointResponse toResponse(LocationPointRecord point, String collectorStaffId) {
        LocationPointPayment payment = paymentFor(point, collectorStaffId)
                .map(transaction -> new LocationPointPayment(transaction.getId(), transaction.getType(),
                        transaction.getAmount(), transaction.getStatus(),
                        mapper.collectorPayment(transaction).memberName(), transaction.getAccountNumber()))
                .orElse(null);
        return new LocationPointResponse(point.getLatitude(), point.getLongitude(), point.getAccuracyMeters(),
                point.getBatteryPercent(), point.getTrigger(), point.getRecordedAt(), point.getReceivedAt(), payment);
    }

    private Optional<TransactionRecord> paymentFor(LocationPointRecord point, String collectorStaffId) {
        if (point.getPaymentIdempotencyKey() == null) {
            return Optional.empty();
        }
        return store.findTransactionByKey(point.getPaymentIdempotencyKey())
                .filter(transaction -> transaction.getChannel() == TransactionChannel.COLLECTOR
                        && collectorStaffId.equals(transaction.getInitiatedByStaffId()));
    }
}
