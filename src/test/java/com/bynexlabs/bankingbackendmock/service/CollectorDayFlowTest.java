package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.CreationResult;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorDaySummary;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorMemberAccount;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorPaymentRequest;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorPaymentResponse;
import com.bynexlabs.bankingbackendmock.DTO.collector.CollectorSubmissionResponse;
import com.bynexlabs.bankingbackendmock.DTO.location.LocationBatchRequest;
import com.bynexlabs.bankingbackendmock.DTO.location.LocationPointRequest;
import com.bynexlabs.bankingbackendmock.constant.AccountType;
import com.bynexlabs.bankingbackendmock.constant.CollectorPaymentType;
import com.bynexlabs.bankingbackendmock.constant.CollectorSubmissionStatus;
import com.bynexlabs.bankingbackendmock.constant.LocationTrigger;
import com.bynexlabs.bankingbackendmock.constant.TransactionStatus;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.store.MockDataSeeder;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.StaffRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The collector app's day against the in-memory data: location, payment, replay, summary, submit, approve. */
@SpringBootTest
class CollectorDayFlowTest {

    private static final BigDecimal AMOUNT = new BigDecimal("25.50");

    @Autowired
    private MockDataSeeder seeder;
    @Autowired
    private MockDataStore store;
    @Autowired
    private CollectorPaymentMockService paymentService;
    @Autowired
    private CollectorLocationMockService locationService;
    @Autowired
    private CollectorSubmissionMockService submissionService;
    @Autowired
    private Clock clock;

    private StaffRecord collector;
    private StaffRecord agent;

    @BeforeEach
    void freshSeed() {
        seeder.reseed();
        collector = store.findStaff(MockDataSeeder.TARKWA_COLLECTOR_ID).orElseThrow();
        agent = store.findStaff(MockDataSeeder.TARKWA_AGENT_ID).orElseThrow();
    }

    @Test
    void paymentIsRefusedWithoutANearbyLocationPoint() {
        LocalDateTime longAgo = LocalDateTime.now(clock).minusHours(6);
        CollectorPaymentRequest request = payment(UUID.randomUUID().toString(), firstSavingsAccount(), longAgo);

        assertThatThrownBy(() -> paymentService.record(request, collector))
                .isInstanceOf(ConflictException.class)
                .hasMessageStartingWith("No location was recorded within 15 minutes");
    }

    @Test
    void recordedPaymentIsReplayedAndCountedThenSubmittedAndApproved() {
        String key = UUID.randomUUID().toString();
        LocalDateTime createdAt = LocalDateTime.now(clock).minusMinutes(5);
        locationService.record(new LocationBatchRequest(List.of(paymentPoint(key, createdAt))), collector);
        CollectorPaymentRequest request = payment(key, firstSavingsAccount(), createdAt);
        int paymentsBefore = paymentService.daySummary(collector, null).count();

        CreationResult<CollectorPaymentResponse> first = paymentService.record(request, collector);
        CreationResult<CollectorPaymentResponse> replay = paymentService.record(request, collector);
        CollectorDaySummary summary = paymentService.daySummary(collector, null);
        CreationResult<CollectorSubmissionResponse> submitted = submissionService.submit(collector);
        CreationResult<CollectorSubmissionResponse> submittedAgain = submissionService.submit(collector);
        CollectorSubmissionResponse approved = submissionService.approve(submitted.body().submissionId(),
                submitted.body().expectedAmount(), agent, false);

        assertThat(first.newlyCreated()).isTrue();
        assertThat(first.body().status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(replay.newlyCreated()).isFalse();
        assertThat(replay.body().transactionId()).isEqualTo(first.body().transactionId());
        assertThat(summary.count()).isEqualTo(paymentsBefore + 1);
        assertThat(submitted.newlyCreated()).isTrue();
        assertThat(submitted.body().status()).isEqualTo(CollectorSubmissionStatus.SUBMITTED);
        assertThat(submittedAgain.newlyCreated()).isFalse();
        assertThat(submittedAgain.body().submissionId()).isEqualTo(submitted.body().submissionId());
        assertThat(approved.status()).isEqualTo(CollectorSubmissionStatus.APPROVED);
        assertThat(submissionService.isClosedForToday(collector.getStaffId())).isTrue();
    }

    @Test
    void reusedKeyForADifferentAmountIsRefused() {
        String key = UUID.randomUUID().toString();
        LocalDateTime createdAt = LocalDateTime.now(clock).minusMinutes(5);
        locationService.record(new LocationBatchRequest(List.of(paymentPoint(key, createdAt))), collector);
        String account = firstSavingsAccount();
        paymentService.record(payment(key, account, createdAt), collector);
        CollectorPaymentRequest changed = payment(key, account, createdAt);
        changed.setAmount(AMOUNT.add(BigDecimal.ONE));

        assertThatThrownBy(() -> paymentService.record(changed, collector))
                .isInstanceOf(ConflictException.class)
                .hasMessage("This idempotency key was already used for a different transaction");
    }

    private String firstSavingsAccount() {
        return paymentService.members(collector).get(0).accounts().stream()
                .filter(account -> account.accountType() == AccountType.SAVINGS)
                .map(CollectorMemberAccount::accountNumber)
                .findFirst()
                .orElseThrow();
    }

    private static CollectorPaymentRequest payment(String key, String accountNumber, LocalDateTime createdAt) {
        return CollectorPaymentRequest.builder()
                .idempotencyKey(key)
                .type(CollectorPaymentType.SAVINGS)
                .accountNumber(accountNumber)
                .amount(AMOUNT)
                .createdAt(createdAt)
                .updatedAt(createdAt)
                .build();
    }

    private static LocationPointRequest paymentPoint(String key, LocalDateTime recordedAt) {
        return LocationPointRequest.builder()
                .latitude(new BigDecimal("5.3"))
                .longitude(new BigDecimal("-1.98"))
                .accuracyMeters(BigDecimal.TEN)
                .batteryPercent(80)
                .trigger(LocationTrigger.PAYMENT)
                .paymentIdempotencyKey(key)
                .recordedAt(recordedAt)
                .build();
    }
}
