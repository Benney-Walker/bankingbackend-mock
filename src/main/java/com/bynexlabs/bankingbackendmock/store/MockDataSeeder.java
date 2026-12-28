package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.config.MockProperties;
import com.bynexlabs.bankingbackendmock.constant.AccountStatus;
import com.bynexlabs.bankingbackendmock.constant.AccountType;
import com.bynexlabs.bankingbackendmock.constant.ApplicationStatus;
import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import com.bynexlabs.bankingbackendmock.constant.CollectorSubmissionStatus;
import com.bynexlabs.bankingbackendmock.constant.FeeType;
import com.bynexlabs.bankingbackendmock.constant.KycDocumentType;
import com.bynexlabs.bankingbackendmock.constant.KycStatus;
import com.bynexlabs.bankingbackendmock.constant.LoanAccountStatus;
import com.bynexlabs.bankingbackendmock.constant.LocationTrigger;
import com.bynexlabs.bankingbackendmock.constant.MembershipStatus;
import com.bynexlabs.bankingbackendmock.constant.Roles;
import com.bynexlabs.bankingbackendmock.constant.ScheduleStatus;
import com.bynexlabs.bankingbackendmock.constant.StaffStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionChannel;
import com.bynexlabs.bankingbackendmock.constant.TransactionStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionType;
import com.bynexlabs.bankingbackendmock.constant.VerificationMethod;
import com.bynexlabs.bankingbackendmock.util.LoanMath;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Fills the store with fake data, the same on every start (IDs and account numbers are derived
 * from fixed seeds), dated relative to today so the collector app's last 7 days have history.
 * The README lists what's seeded and which records test which answers.
 */
@Component
@RequiredArgsConstructor
public class MockDataSeeder {

    public static final UUID TARKWA_BRANCH_ID = fixedId("branch-tarkwa");
    public static final UUID TAKORADI_BRANCH_ID = fixedId("branch-takoradi");
    public static final String ADMIN_ID = "PC900100";
    public static final String TARKWA_AGENT_ID = "PC900101";
    public static final String TARKWA_COLLECTOR_ID = "PC900102";
    public static final String SPARE_COLLECTOR_ID = "PC900103";
    public static final String TAKORADI_AGENT_ID = "PC900104";
    public static final String TAKORADI_COLLECTOR_ID = "PC900105";
    public static final String INACTIVE_COLLECTOR_ID = "PC900106";

    // bankingbackend stores staff names in capitals and a missing middle name as one space.
    private static final String NO_MIDDLE_NAME = " ";
    private static final ZoneId ACCRA = ZoneId.of("Africa/Accra");

    private static final BigDecimal FIRST_DEPOSIT_SHARES = new BigDecimal("50.00");
    private static final BigDecimal WITHDRAWAL_FEE = new BigDecimal("2.00");
    private static final int COLLECTOR_HISTORY_DAYS = 6;
    private static final LocalTime FIRST_PAYMENT_TIME = LocalTime.of(9, 15);
    private static final LocalTime FIRST_POINT_TIME = LocalTime.of(8, 30);
    private static final LocalTime LAST_POINT_TIME = LocalTime.of(16, 30);
    private static final LocalTime SUBMISSION_TIME = LocalTime.of(17, 0);
    private static final int MINUTES_BETWEEN_PAYMENTS = 75;
    private static final int MINUTES_BETWEEN_POINTS = 30;
    private static final String[] OCCUPATIONS = {"Trader", "Seamstress", "Miner", "Teacher", "Farmer", "Hairdresser",
        "Driver", "Caterer", "Carpenter", "Nurse"};
    private static final String[] COLLECTOR_AMOUNTS = {"20.00", "45.50", "100.00", "15.00", "60.00", "35.00", "150.00",
        "25.00", "80.00", "50.00"};

    private final MockDataStore store;
    private final MockProperties properties;
    private final Clock clock;
    private final List<MemberRecord> tarkwaFunded = new ArrayList<>();
    private final List<MemberRecord> takoradiFunded = new ArrayList<>();
    private int keyCounter;

    @PostConstruct
    void seedOnStartup() {
        reseed();
    }

    /** Empties the store and seeds it again (POST /mock/v1/reset). */
    public void reseed() {
        store.locked(() -> {
            store.clear();
            tarkwaFunded.clear();
            takoradiFunded.clear();
            keyCounter = 0;
            // Whole seconds, so seeded times read cleanly in the apps.
            LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
            store.setSettings(defaultSettings(now));
            seedBranches(now);
            seedStaff(now);
            seedMembers(now);
            seedCollectorHistory(now);
            seedLoans(now);
            seedUpdateProposal(now);
        });
    }

    // bankingbackend's values before V54 emptied them, saved once by the seeded manager.
    private static SettingsRecord defaultSettings(LocalDateTime now) {
        return SettingsRecord.builder()
                .initialShareAmount(FIRST_DEPOSIT_SHARES)
                .minFirstDeposit(new BigDecimal("100.00"))
                .withdrawalMinBalance(new BigDecimal("20.00"))
                .withdrawalDailyLimit(new BigDecimal("10000.00"))
                .withdrawalFeeEnabled(true)
                .withdrawalFeeType(FeeType.FLAT)
                .withdrawalFeeValue(WITHDRAWAL_FEE)
                .loanMinMembershipMonths(3)
                .version(1)
                .updatedAt(now.minusYears(1).atZone(ACCRA).toInstant())
                .updatedBy(ADMIN_ID)
                .configured(true)
                .build();
    }

    private void seedBranches(LocalDateTime now) {
        LocalDateTime opened = now.minusYears(1);
        store.getBranches().put(TARKWA_BRANCH_ID, BranchRecord.builder().id(TARKWA_BRANCH_ID).name("TARKWA")
                .location("Tarkwa, Western Region").main(true).createdAt(opened).build());
        store.getBranches().put(TAKORADI_BRANCH_ID, BranchRecord.builder().id(TAKORADI_BRANCH_ID).name("TAKORADI")
                .location("Takoradi, Western Region").main(false).createdAt(opened).build());
    }

    private void seedStaff(LocalDateTime now) {
        addStaff("Ama", "Serwaa", "Mensah", Roles.MANAGER, TARKWA_BRANCH_ID, StaffStatus.ACTIVE, now);
        addStaff("Kwame", null, "Boateng", Roles.AGENT, TARKWA_BRANCH_ID, StaffStatus.ACTIVE, now);
        addStaff("Kofi", null, "Asante", Roles.COLLECTOR, TARKWA_BRANCH_ID, StaffStatus.ACTIVE, now);
        addStaff("Yaw", null, "Darko", Roles.COLLECTOR, TARKWA_BRANCH_ID, StaffStatus.ACTIVE, now);
        addStaff("Efua", null, "Owusu", Roles.AGENT, TAKORADI_BRANCH_ID, StaffStatus.ACTIVE, now);
        addStaff("Abena", null, "Quaye", Roles.COLLECTOR, TAKORADI_BRANCH_ID, StaffStatus.ACTIVE, now);
        addStaff("Kojo", null, "Annan", Roles.COLLECTOR, TARKWA_BRANCH_ID, StaffStatus.INACTIVE, now);
    }

    private void addStaff(String firstName, String middleName, String lastName, Roles role, UUID branchId,
                          StaffStatus status, LocalDateTime now) {
        String staffId = store.nextStaffId();
        int number = store.getStaff().size() + 1;
        LocalDateTime created = now.minusMonths(10).plusDays(number);
        store.getStaff().put(staffId, StaffRecord.builder()
                .staffId(staffId)
                .firstName(firstName.toUpperCase(Locale.ROOT))
                .middleName(middleName == null ? NO_MIDDLE_NAME : middleName.toUpperCase(Locale.ROOT))
                .lastName(lastName.toUpperCase(Locale.ROOT))
                .dateOfBirth(LocalDate.of(1985 + number, number, 10 + number))
                .phoneNumber(String.format("020%07d", 5000000 + number))
                .email(firstName.toLowerCase(Locale.ROOT) + "." + lastName.toLowerCase(Locale.ROOT) + "@penco.test")
                .residentialAddress("Staff quarters " + number + ", " + store.branchName(branchId))
                .branchId(branchId)
                .roles(new ArrayList<>(List.of(role)))
                .status(status)
                .password(properties.staffPassword())
                .createdAt(created)
                .updatedAt(created)
                .build());
        audit(null, AuditAction.STAFF_CREATED, AuditTargetType.STAFF, staffId, "Roles [" + role + "]", created);
    }

    private void seedMembers(LocalDateTime now) {
        int index = 1;
        index = addMember(index, "Akosua", null, "Frimpong", TARKWA_BRANCH_ID, MemberSeedKind.FUNDED, AccountType.SAVINGS, now);
        index = addMember(index, "Kwabena", null, "Osei", TARKWA_BRANCH_ID, MemberSeedKind.FUNDED, AccountType.SAVINGS, now);
        index = addMember(index, "Adwoa", "Pokua", "Agyeman", TARKWA_BRANCH_ID, MemberSeedKind.FUNDED, AccountType.SAVINGS, now);
        index = addMember(index, "Yaa", null, "Asantewaa", TARKWA_BRANCH_ID, MemberSeedKind.FUNDED, AccountType.SAVINGS, now);
        index = addMember(index, "Kwaku", null, "Ampofo", TARKWA_BRANCH_ID, MemberSeedKind.FUNDED, AccountType.SAVINGS, now);
        index = addMember(index, "Afia", null, "Boakye", TARKWA_BRANCH_ID, MemberSeedKind.FUNDED, AccountType.SAVINGS, now);
        index = addMember(index, "Kojo", null, "Badu", TARKWA_BRANCH_ID, MemberSeedKind.FUNDED, AccountType.CURRENT, now);
        index = addMember(index, "Akua", null, "Donkor", TARKWA_BRANCH_ID, MemberSeedKind.FUNDED, AccountType.SAVINGS, now);
        index = addMember(index, "Kweku", null, "Sarpong", TARKWA_BRANCH_ID, MemberSeedKind.FUNDED, AccountType.SAVINGS, now);
        index = addMember(index, "Esi", null, "Nkrumah", TARKWA_BRANCH_ID, MemberSeedKind.NO_FIRST_DEPOSIT, AccountType.SAVINGS, now);
        index = addMember(index, "Fiifi", null, "Arthur", TARKWA_BRANCH_ID, MemberSeedKind.FROZEN_SAVINGS, AccountType.SAVINGS, now);
        index = addMember(index, "Abenaa", null, "Ofori", TARKWA_BRANCH_ID, MemberSeedKind.PENDING_REVIEW, AccountType.SAVINGS, now);
        index = addMember(index, "Dzifa", null, "Amegashie", TARKWA_BRANCH_ID, MemberSeedKind.PENDING_REJECTED, AccountType.SAVINGS, now);
        index = addMember(index, "Selorm", null, "Agbeko", TARKWA_BRANCH_ID, MemberSeedKind.PENDING_NO_KYC, AccountType.CURRENT, now);
        index = addMember(index, "Ekow", null, "Mensah", TAKORADI_BRANCH_ID, MemberSeedKind.FUNDED, AccountType.SAVINGS, now);
        index = addMember(index, "Araba", null, "Essien", TAKORADI_BRANCH_ID, MemberSeedKind.FUNDED, AccountType.SAVINGS, now);
        index = addMember(index, "Kobina", null, "Hagan", TAKORADI_BRANCH_ID, MemberSeedKind.FUNDED, AccountType.SAVINGS, now);
        addMember(index, "Ewurabena", null, "Quansah", TAKORADI_BRANCH_ID, MemberSeedKind.PENDING_REVIEW, AccountType.SAVINGS, now);
    }

    /** Adds one member with accounts, KYC and office history for their situation; returns the next index. */
    private int addMember(int index, String firstName, String middleName, String lastName, UUID branchId,
                          MemberSeedKind kind, AccountType selected, LocalDateTime now) {
        boolean active = kind == MemberSeedKind.FUNDED || kind == MemberSeedKind.NO_FIRST_DEPOSIT
                || kind == MemberSeedKind.FROZEN_SAVINGS;
        String registeredBy = branchId.equals(TARKWA_BRANCH_ID) ? TARKWA_AGENT_ID : TAKORADI_AGENT_ID;
        LocalDateTime registered = now.minusDays(150L + index * 3L).with(LocalTime.of(10, 0));
        MemberRecord member = MemberRecord.builder()
                .id(fixedId("member-" + index))
                .firstName(firstName)
                .middleName(middleName)
                .lastName(lastName)
                .dateOfBirth(LocalDate.of(1970 + index, 1 + index % 12, 1 + index % 27))
                .phoneNumber(String.format("024%07d", 1000000 + index))
                .residentialAddress("House " + (10 + index) + ", " + store.branchName(branchId))
                .occupation(OCCUPATIONS[index % OCCUPATIONS.length])
                .status(active ? MembershipStatus.ACTIVE : MembershipStatus.PENDING)
                .registeredByStaffId(registeredBy)
                .branchId(branchId)
                .createdAt(registered)
                .updatedAt(registered)
                .build();
        store.getMembers().put(member.getId(), member);
        AccountStatus accountStatus = active ? AccountStatus.ACTIVE : AccountStatus.INACTIVE;
        AccountRecord shares = addAccount(member, AccountType.SHARES, accountStatus, registered);
        AccountRecord main = addAccount(member, selected, accountStatus, registered);
        audit(registeredBy, AuditAction.MEMBER_REGISTERED, AuditTargetType.MEMBER, member.getId(),
                "Selected account " + selected, registered);
        addKyc(member, kind, index, registered.plusHours(1));
        if (kind == MemberSeedKind.FUNDED || kind == MemberSeedKind.FROZEN_SAVINGS) {
            addOfficeHistory(member, main, shares, index, registered, now, registeredBy);
        }
        if (kind == MemberSeedKind.FROZEN_SAVINGS) {
            main.setStatus(AccountStatus.FROZEN);
        }
        if (kind == MemberSeedKind.FUNDED && selected == AccountType.SAVINGS) {
            (branchId.equals(TARKWA_BRANCH_ID) ? tarkwaFunded : takoradiFunded).add(member);
        }
        return index + 1;
    }

    private AccountRecord addAccount(MemberRecord member, AccountType type, AccountStatus status, LocalDateTime created) {
        AccountRecord account = AccountRecord.builder()
                .accountNumber(store.nextAccountNumber())
                .memberId(member.getId())
                .type(type)
                .status(status)
                .currentBalance(BigDecimal.ZERO)
                .availableBalance(BigDecimal.ZERO)
                .createdAt(created)
                .build();
        store.getAccounts().put(account.getAccountNumber(), account);
        return account;
    }

    private void addKyc(MemberRecord member, MemberSeedKind kind, int index, LocalDateTime submitted) {
        if (kind == MemberSeedKind.PENDING_NO_KYC) {
            return;
        }
        KycRecord record = KycRecord.builder()
                .memberId(member.getId())
                .documentType(KycDocumentType.ECOWAS_CARD)
                .idNumber(String.format("GHA-7000000%02d-%d", index, index % 10))
                .submittedAt(submitted)
                .build();
        switch (kind) {
            case PENDING_REVIEW -> {
                record.setStatus(KycStatus.MANUAL_REVIEW);
                record.setVerificationMethod(VerificationMethod.AUTOMATED);
                record.setReason("Date of birth read with 72% confidence (85% needed)");
            }
            case PENDING_REJECTED -> {
                record.setStatus(KycStatus.REJECTED);
                record.setVerificationMethod(VerificationMethod.MANUAL);
                record.setReviewedByStaffId(ADMIN_ID);
                record.setReason("The photo is blurred; upload a clearer picture of the card");
            }
            default -> {
                record.setStatus(KycStatus.VERIFIED);
                record.setVerificationMethod(VerificationMethod.AUTOMATED);
                record.setVerifiedAt(submitted.plusMinutes(2));
            }
        }
        store.getKycRecords().put(member.getId(), record);
        audit(null, record.getStatus() == KycStatus.VERIFIED ? AuditAction.KYC_AUTO_VERIFIED : AuditAction.KYC_SUBMITTED,
                AuditTargetType.MEMBER, member.getId(), null, submitted);
    }

    // First deposit (with the share part), a later deposit, and for some members a share purchase or withdrawal.
    private void addOfficeHistory(MemberRecord member, AccountRecord main, AccountRecord shares, int index,
                                  LocalDateTime registered, LocalDateTime now, String staffId) {
        BigDecimal firstDeposit = new BigDecimal(300 + index * 25).setScale(2);
        TransactionRecord first = officeTransaction(TransactionType.DEPOSIT, firstDeposit, main, staffId,
                registered.plusDays(1));
        first.setShareAmount(FIRST_DEPOSIT_SHARES);
        first.setCounterpartyAccountNumber(shares.getAccountNumber());
        main.credit(firstDeposit.subtract(FIRST_DEPOSIT_SHARES));
        shares.credit(FIRST_DEPOSIT_SHARES);
        BigDecimal deposit = new BigDecimal(150 + index * 10).setScale(2);
        officeTransaction(TransactionType.DEPOSIT, deposit, main, staffId, now.minusDays(21).with(LocalTime.of(11, 30)));
        main.credit(deposit);
        if (index % 2 == 0) {
            BigDecimal purchase = new BigDecimal("100.00");
            officeTransaction(TransactionType.SHARES, purchase, shares, staffId, now.minusDays(14).with(LocalTime.of(10, 15)));
            shares.credit(purchase);
        }
        if (index % 3 == 0) {
            BigDecimal withdrawal = new BigDecimal("60.00");
            TransactionRecord out = officeTransaction(TransactionType.WITHDRAWAL, withdrawal, main, staffId,
                    now.minusDays(7).with(LocalTime.of(14, 0)));
            out.setFeeAmount(WITHDRAWAL_FEE);
            main.debit(withdrawal.add(WITHDRAWAL_FEE));
        }
    }

    private TransactionRecord officeTransaction(TransactionType type, BigDecimal amount, AccountRecord account,
                                                String staffId, LocalDateTime when) {
        TransactionRecord transaction = TransactionRecord.builder()
                .id(UUID.randomUUID())
                .idempotencyKey(nextKey())
                .type(type)
                .amount(amount)
                .accountNumber(account.getAccountNumber())
                .status(TransactionStatus.COMPLETED)
                .initiatedByStaffId(staffId)
                .channel(TransactionChannel.OFFICE)
                .createdAt(when)
                .postedAt(when)
                .build();
        store.getTransactions().add(transaction);
        return transaction;
    }

    // The last 6 days, each handed in and approved, plus two payments earlier today for the Tarkwa collector.
    private void seedCollectorHistory(LocalDateTime now) {
        for (int daysAgo = COLLECTOR_HISTORY_DAYS; daysAgo >= 1; daysAgo--) {
            LocalDate day = now.toLocalDate().minusDays(daysAgo);
            BigDecimal surplus = daysAgo == 3 ? new BigDecimal("5.00") : BigDecimal.ZERO;
            seedCollectorDay(TARKWA_COLLECTOR_ID, TARKWA_AGENT_ID, tarkwaFunded, day, 3 + daysAgo % 3, surplus);
        }
        for (int daysAgo = 2; daysAgo >= 1; daysAgo--) {
            LocalDate day = now.toLocalDate().minusDays(daysAgo);
            seedCollectorDay(TAKORADI_COLLECTOR_ID, TAKORADI_AGENT_ID, takoradiFunded, day, 2, BigDecimal.ZERO);
        }
        seedToday(now);
    }

    private void seedCollectorDay(String collectorId, String approverId, List<MemberRecord> members, LocalDate day,
                                  int paymentCount, BigDecimal surplus) {
        addRoutePoints(collectorId, day.atTime(FIRST_POINT_TIME), day.atTime(LAST_POINT_TIME));
        List<TransactionRecord> payments = new ArrayList<>();
        for (int number = 0; number < paymentCount; number++) {
            LocalDateTime when = day.atTime(FIRST_PAYMENT_TIME).plusMinutes((long) number * MINUTES_BETWEEN_PAYMENTS);
            payments.add(collectorPayment(collectorId, members.get((day.getDayOfMonth() + number) % members.size()),
                    number, when));
        }
        BigDecimal expected = payments.stream().map(TransactionRecord::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        LocalDateTime submitted = day.atTime(SUBMISSION_TIME);
        LocalDateTime approved = submitted.plusMinutes(40);
        StaffRecord collector = store.getStaff().get(collectorId);
        SubmissionRecord submission = SubmissionRecord.builder()
                .id(UUID.randomUUID())
                .collectorStaffId(collectorId)
                .branchId(collector.getBranchId())
                .status(CollectorSubmissionStatus.APPROVED)
                .submittedAt(submitted)
                .paymentCount(payments.size())
                .expectedAmount(expected)
                .failedCount(0)
                .failedAmount(BigDecimal.ZERO)
                .countedAmount(expected.add(surplus))
                .overageAmount(surplus)
                .approvedByStaffId(approverId)
                .approvedAt(approved)
                .build();
        store.getSubmissions().add(submission);
        payments.forEach(payment -> payment.setSubmissionId(submission.getId()));
        store.getTransactions().add(TransactionRecord.builder()
                .id(UUID.randomUUID())
                .idempotencyKey("collector-handover-" + submission.getId())
                .type(TransactionType.COLLECTOR_HANDOVER)
                .amount(expected.add(surplus))
                .status(TransactionStatus.COMPLETED)
                .initiatedByStaffId(approverId)
                .collectorStaffId(collectorId)
                .channel(TransactionChannel.OFFICE)
                .description("Cash handed in by collector " + collectorId)
                .createdAt(approved)
                .postedAt(approved)
                .build());
    }

    private void seedToday(LocalDateTime now) {
        LocalDateTime firstPayment = now.minusMinutes(90);
        if (!firstPayment.toLocalDate().equals(now.toLocalDate())) {
            return;
        }
        LocalDateTime firstPoint = firstPayment.minusMinutes(20);
        LocalDateTime startOfDay = now.toLocalDate().atStartOfDay();
        addRoutePoints(TARKWA_COLLECTOR_ID, firstPoint.isBefore(startOfDay) ? startOfDay : firstPoint, now.minusMinutes(5));
        collectorPayment(TARKWA_COLLECTOR_ID, tarkwaFunded.get(0), 0, firstPayment);
        collectorPayment(TARKWA_COLLECTOR_ID, tarkwaFunded.get(1), 2, now.minusMinutes(45));
    }

    /** Every third payment buys shares; the rest are savings deposits. Each has its PAYMENT location point. */
    private TransactionRecord collectorPayment(String collectorId, MemberRecord member, int number, LocalDateTime when) {
        boolean shares = number % 3 == 2;
        AccountRecord account = store.accountOfType(member.getId(), shares ? AccountType.SHARES : AccountType.SAVINGS)
                .orElseThrow();
        BigDecimal amount = new BigDecimal(COLLECTOR_AMOUNTS[(when.getDayOfMonth() + number) % COLLECTOR_AMOUNTS.length]);
        String key = UUID.nameUUIDFromBytes((collectorId + "-" + when).getBytes(StandardCharsets.UTF_8)).toString();
        TransactionRecord payment = TransactionRecord.builder()
                .id(UUID.randomUUID())
                .idempotencyKey(key)
                .type(shares ? TransactionType.SHARES : TransactionType.DEPOSIT)
                .amount(amount)
                .accountNumber(account.getAccountNumber())
                .status(TransactionStatus.COMPLETED)
                .initiatedByStaffId(collectorId)
                .channel(TransactionChannel.COLLECTOR)
                .createdAt(when)
                .updatedAt(when)
                .receivedAt(when.plusMinutes(5))
                .postedAt(when.plusMinutes(5))
                .build();
        store.getTransactions().add(payment);
        account.credit(amount);
        store.getLocationPoints().add(point(collectorId, when, LocationTrigger.PAYMENT, key, number));
        return payment;
    }

    private void addRoutePoints(String collectorId, LocalDateTime from, LocalDateTime to) {
        int number = 0;
        for (LocalDateTime time = from; !time.isAfter(to); time = time.plusMinutes(MINUTES_BETWEEN_POINTS)) {
            store.getLocationPoints().add(point(collectorId, time, LocationTrigger.EVERY_5_MIN, null, number++));
        }
    }

    // Points wander a little around the branch town so the trail draws a route.
    private LocationPointRecord point(String collectorId, LocalDateTime when, LocationTrigger trigger, String paymentKey,
                                      int step) {
        boolean tarkwa = TARKWA_BRANCH_ID.equals(store.getStaff().get(collectorId).getBranchId());
        BigDecimal latitude = new BigDecimal(tarkwa ? "5.3006" : "4.8975").add(new BigDecimal(step).movePointLeft(3));
        BigDecimal longitude = new BigDecimal(tarkwa ? "-1.9832" : "-1.7603").add(new BigDecimal(step % 4).movePointLeft(3));
        return LocationPointRecord.builder()
                .collectorStaffId(collectorId)
                .latitude(latitude)
                .longitude(longitude)
                .accuracyMeters(new BigDecimal("12.5"))
                .batteryPercent(Math.max(20, 95 - step * 3))
                .trigger(trigger)
                .paymentIdempotencyKey(paymentKey)
                .recordedAt(when)
                .receivedAt(when.plusMinutes(1))
                .build();
    }

    private void seedLoans(LocalDateTime now) {
        LoanProductRecord starter = addProduct("Susu Starter Loan", "12.00", "500.00", "5000.00", 12, FeeType.FLAT,
                "20.00", 1, true, now);
        LoanProductRecord business = addProduct("Business Growth Loan", "18.00", "2000.00", "20000.00", 24,
                FeeType.PERCENTAGE, "2.00", 2, true, now);
        addProduct("Festive Season Loan", "10.00", "200.00", "2000.00", 6, FeeType.FLAT, "0.00", 0, false, now);
        seedActiveLoan(starter, tarkwaFunded.get(0), tarkwaFunded.get(2), now);
        LoanApplicationRecord pending = application(tarkwaFunded.get(1), starter, "1000.00", 6, now.minusDays(2),
                List.of(tarkwaFunded.get(3).getId()));
        pending.setPurpose("Restock the provisions shop");
        LoanApplicationRecord rejected = application(tarkwaFunded.get(4), business, "5000.00", 12, now.minusDays(9),
                List.of(tarkwaFunded.get(5).getId(), tarkwaFunded.get(6).getId()));
        rejected.setStatus(ApplicationStatus.REJECTED);
        rejected.setRejectionReason("Savings history too short for this amount; apply for less");
        rejected.setReviewedByStaffId(ADMIN_ID);
        rejected.setReviewedAt(now.minusDays(8));
    }

    private LoanProductRecord addProduct(String name, String rate, String min, String max, int maxTerm, FeeType feeType,
                                         String fee, int guarantors, boolean active, LocalDateTime now) {
        LoanProductRecord product = LoanProductRecord.builder()
                .id(store.nextLoanProductId())
                .name(name)
                .interestRatePercent(new BigDecimal(rate))
                .minAmount(new BigDecimal(min))
                .maxAmount(new BigDecimal(max))
                .maxTermMonths(maxTerm)
                .processingFeeType(feeType)
                .processingFeeValue(new BigDecimal(fee))
                .guarantorsRequired(guarantors)
                .active(active)
                .updatedAt(now.minusMonths(4))
                .updatedBy(ADMIN_ID)
                .build();
        store.getLoanProducts().put(product.getId(), product);
        return product;
    }

    private LoanApplicationRecord application(MemberRecord member, LoanProductRecord product, String amount, int months,
                                              LocalDateTime created, List<UUID> guarantors) {
        LoanApplicationRecord application = LoanApplicationRecord.builder()
                .id(UUID.randomUUID())
                .memberId(member.getId())
                .productId(product.getId())
                .requestedAmount(new BigDecimal(amount))
                .termMonths(months)
                .status(ApplicationStatus.PENDING)
                .appliedByStaffId(TARKWA_AGENT_ID)
                .createdAt(created)
                .guarantorMemberIds(new ArrayList<>(guarantors))
                .build();
        store.getLoanApplications().put(application.getId(), application);
        return application;
    }

    // Paid out 70 days ago: the first installment paid in full, the second overdue and part paid.
    private void seedActiveLoan(LoanProductRecord product, MemberRecord borrower, MemberRecord guarantor, LocalDateTime now) {
        BigDecimal amount = new BigDecimal("2000.00");
        int months = 6;
        LocalDateTime paidOut = now.minusDays(70).with(LocalTime.of(12, 0));
        LoanApplicationRecord application = application(borrower, product, "2000.00", months, paidOut.minusDays(2),
                List.of(guarantor.getId()));
        application.setPurpose("Buy a chest freezer for the shop");
        BigDecimal interest = LoanMath.totalInterest(amount, product.getInterestRatePercent().movePointLeft(2), months);
        BigDecimal fee = LoanMath.processingFee(product.getProcessingFeeType(), product.getProcessingFeeValue(), amount);
        AccountRecord account = store.accountOfType(borrower.getId(), AccountType.SAVINGS).orElseThrow();
        TransactionRecord disbursement = officeTransaction(TransactionType.LOAN_DISBURSEMENT, amount, account, ADMIN_ID, paidOut);
        disbursement.setIdempotencyKey("loan-disbursement-" + application.getId());
        disbursement.setFeeAmount(fee);
        disbursement.setDescription(product.getName() + " loan");
        account.credit(amount.subtract(fee));
        List<InstallmentRecord> installments = LoanMath.schedule(amount, interest, months, paidOut.toLocalDate());
        InstallmentRecord firstInstallment = installments.get(0);
        payInstallment(firstInstallment, firstInstallment.getAmount(), account);
        firstInstallment.setStatus(ScheduleStatus.PAID);
        InstallmentRecord secondInstallment = installments.get(1);
        payInstallment(secondInstallment, new BigDecimal("150.00"), account);
        secondInstallment.setStatus(ScheduleStatus.OVERDUE);
        LoanRecord loan = LoanRecord.builder()
                .id(fixedId("loan-1"))
                .applicationId(application.getId())
                .memberId(borrower.getId())
                .accountNumber(account.getAccountNumber())
                .productName(product.getName())
                .amount(amount)
                .interestRatePercent(product.getInterestRatePercent())
                .totalInterest(interest)
                .processingFee(fee)
                .termMonths(months)
                .disbursementDate(paidOut.toLocalDate())
                .maturityDate(installments.get(months - 1).getDueDate())
                .status(LoanAccountStatus.ACTIVE)
                .createdAt(paidOut)
                .installments(new ArrayList<>(installments))
                .build();
        store.getLoans().put(loan.getId(), loan);
        application.setStatus(ApplicationStatus.APPROVED);
        application.setApprovedAmount(amount);
        application.setReviewedByStaffId(ADMIN_ID);
        application.setReviewedAt(paidOut);
        application.setLoanId(loan.getId());
        audit(ADMIN_ID, AuditAction.LOAN_APPROVED, AuditTargetType.LOAN_APPLICATION, application.getId(),
                "Approved GHS 2000.00", paidOut);
    }

    // The daily repayment job takes installments from the member's account (channel SYSTEM).
    private void payInstallment(InstallmentRecord installment, BigDecimal paid, AccountRecord account) {
        LocalDateTime when = installment.getDueDate().atTime(LocalTime.of(23, 30));
        TransactionRecord payment = TransactionRecord.builder()
                .id(UUID.randomUUID())
                .idempotencyKey(nextKey())
                .type(TransactionType.LOAN_PAYMENT)
                .amount(paid)
                .accountNumber(account.getAccountNumber())
                .status(TransactionStatus.COMPLETED)
                .channel(TransactionChannel.SYSTEM)
                .description("Installment " + installment.getNumber())
                .createdAt(when)
                .postedAt(when)
                .build();
        store.getTransactions().add(payment);
        account.debit(paid);
        installment.setPaid(paid);
    }

    private void seedUpdateProposal(LocalDateTime now) {
        MemberRecord member = tarkwaFunded.get(3);
        MemberUpdateProposalRecord proposal = MemberUpdateProposalRecord.builder()
                .id(fixedId("update-request-1"))
                .memberId(member.getId())
                .status(ApplicationStatus.PENDING)
                .phoneNumber("0249990001")
                .residentialAddress(member.getResidentialAddress())
                .occupation("Shop owner")
                .requestedByStaffId(TARKWA_AGENT_ID)
                .requestedAt(now.minusDays(1))
                .build();
        store.getMemberUpdateProposals().put(proposal.getId(), proposal);
    }

    private void audit(String actor, AuditAction action, AuditTargetType targetType, Object targetId, String details,
                       LocalDateTime when) {
        Instant occurredAt = when.atZone(ACCRA).toInstant();
        store.getAuditLog().add(AuditRecord.builder()
                .id(store.nextAuditId())
                .occurredAt(occurredAt)
                .actorStaffId(actor)
                .action(action)
                .targetType(targetType)
                .targetId(String.valueOf(targetId))
                .details(details)
                .build());
    }

    private String nextKey() {
        return "seed-" + (++keyCounter);
    }

    private static UUID fixedId(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }
}
