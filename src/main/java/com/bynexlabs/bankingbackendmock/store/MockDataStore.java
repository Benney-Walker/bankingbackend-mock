package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.AccountType;
import com.bynexlabs.bankingbackendmock.constant.ServiceStatus;
import com.bynexlabs.bankingbackendmock.constant.TransactionType;
import lombok.Getter;
import lombok.Setter;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Everything the mock knows, in memory instead of PostgreSQL. Every service call runs inside
 * {@link #locked(Supplier)}, so one request at a time changes the data: the in-memory stand-in
 * for bankingbackend's row locks. A restart, or {@code POST /mock/v1/reset}, brings back the seed.
 */
@Getter
@Component
public class MockDataStore {

    private static final String STAFF_ID_PREFIX = "PC";
    private static final long FIRST_STAFF_NUMBER = 900100;
    private static final long FIRST_ACCOUNT_COUNTER = 10000;
    private static final int ACCOUNT_SUFFIX_BOUND = 100000;
    private static final long ACCOUNT_SUFFIX_SEED = 2026;

    private final ReentrantLock lock = new ReentrantLock();

    private final Map<UUID, BranchRecord> branches = new LinkedHashMap<>();
    private final Map<String, StaffRecord> staff = new LinkedHashMap<>();
    private final Map<UUID, MemberRecord> members = new LinkedHashMap<>();
    private final Map<String, AccountRecord> accounts = new LinkedHashMap<>();
    private final List<TransactionRecord> transactions = new ArrayList<>();
    private final Map<UUID, KycRecord> kycRecords = new LinkedHashMap<>();
    private final List<SubmissionRecord> submissions = new ArrayList<>();
    private final List<LocationPointRecord> locationPoints = new ArrayList<>();
    private final Map<Integer, LoanProductRecord> loanProducts = new LinkedHashMap<>();
    private final Map<UUID, LoanApplicationRecord> loanApplications = new LinkedHashMap<>();
    private final Map<UUID, LoanRecord> loans = new LinkedHashMap<>();
    private final List<AuditRecord> auditLog = new ArrayList<>();
    private final Map<UUID, MemberUpdateProposalRecord> memberUpdateProposals = new LinkedHashMap<>();
    private final Map<UUID, SessionRecord> sessions = new LinkedHashMap<>();
    private final Map<String, RefreshTokenRecord> refreshTokens = new LinkedHashMap<>();
    private final Map<String, ResetCodeRecord> resetCodes = new LinkedHashMap<>();
    private final Map<UUID, DeviceTieRecord> deviceTies = new LinkedHashMap<>();
    /** Service-status command IDs (jti) already applied, so a replayed command is refused. */
    private final Set<String> usedCommandIds = new HashSet<>();

    @Setter
    private SettingsRecord settings;
    @Setter
    private ServiceStatus serviceStatus = ServiceStatus.ACTIVE;

    private long nextStaffNumber = FIRST_STAFF_NUMBER;
    private long nextAccountCounter = FIRST_ACCOUNT_COUNTER;
    private long nextAuditId = 1;
    private int nextLoanProductId = 1;
    // Seeded, so the same seed data gets the same account numbers on every start.
    private Random accountSuffixRandom = new Random(ACCOUNT_SUFFIX_SEED);

    public <T> T locked(Supplier<T> work) {
        lock.lock();
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }

    public void locked(Runnable work) {
        lock.lock();
        try {
            work.run();
        } finally {
            lock.unlock();
        }
    }

    /** Empties everything; the seeder fills it again. Call inside {@link #locked(Runnable)}. */
    public void clear() {
        branches.clear();
        staff.clear();
        members.clear();
        accounts.clear();
        transactions.clear();
        kycRecords.clear();
        submissions.clear();
        locationPoints.clear();
        loanProducts.clear();
        loanApplications.clear();
        loans.clear();
        auditLog.clear();
        memberUpdateProposals.clear();
        sessions.clear();
        refreshTokens.clear();
        resetCodes.clear();
        deviceTies.clear();
        usedCommandIds.clear();
        settings = null;
        serviceStatus = ServiceStatus.ACTIVE;
        nextStaffNumber = FIRST_STAFF_NUMBER;
        nextAccountCounter = FIRST_ACCOUNT_COUNTER;
        nextAuditId = 1;
        nextLoanProductId = 1;
        accountSuffixRandom = new Random(ACCOUNT_SUFFIX_SEED);
    }

    /** Next staff ID from the shared counter: "PC" and a number from 900100, as bankingbackend's IdGenerator. */
    public String nextStaffId() {
        return STAFF_ID_PREFIX + nextStaffNumber++;
    }

    /** bankingbackend's account-number format: a counter followed by a 5-digit suffix. */
    public String nextAccountNumber() {
        String number;
        do {
            number = nextAccountCounter++ + String.format("%05d", accountSuffixRandom.nextInt(ACCOUNT_SUFFIX_BOUND));
        } while (accounts.containsKey(number));
        return number;
    }

    public long nextAuditId() {
        return nextAuditId++;
    }

    public int nextLoanProductId() {
        return nextLoanProductId++;
    }

    public Optional<StaffRecord> findStaff(String staffId) {
        return staffId == null ? Optional.empty() : Optional.ofNullable(staff.get(staffId.trim()));
    }

    public Optional<MemberRecord> findMember(UUID memberId) {
        return memberId == null ? Optional.empty() : Optional.ofNullable(members.get(memberId));
    }

    public Optional<AccountRecord> findAccount(String accountNumber) {
        return accountNumber == null ? Optional.empty() : Optional.ofNullable(accounts.get(accountNumber.trim()));
    }

    public Optional<BranchRecord> findBranch(UUID branchId) {
        return branchId == null ? Optional.empty() : Optional.ofNullable(branches.get(branchId));
    }

    public String branchName(UUID branchId) {
        return findBranch(branchId).map(BranchRecord::getName).orElse(null);
    }

    public List<AccountRecord> accountsOf(UUID memberId) {
        return accounts.values().stream().filter(account -> account.getMemberId().equals(memberId)).toList();
    }

    public Optional<AccountRecord> accountOfType(UUID memberId, AccountType type) {
        return accountsOf(memberId).stream().filter(account -> account.getType() == type).findFirst();
    }

    public MemberRecord memberOf(AccountRecord account) {
        return members.get(account.getMemberId());
    }

    /** True once the member has a completed deposit: the first one is always made at the office. */
    public boolean hasMadeFirstDeposit(UUID memberId) {
        return transactions.stream().anyMatch(transaction -> transaction.getType() == TransactionType.DEPOSIT
                && transaction.isCompleted()
                && findAccount(transaction.getAccountNumber())
                .map(account -> account.getMemberId().equals(memberId))
                .orElse(false));
    }

    public Optional<TransactionRecord> findTransactionByKey(String idempotencyKey) {
        return transactions.stream().filter(transaction -> transaction.getIdempotencyKey().equals(idempotencyKey))
                .findFirst();
    }
}
