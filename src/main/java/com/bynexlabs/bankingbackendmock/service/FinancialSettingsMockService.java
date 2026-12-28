package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.settings.FinancialSettingsResponse;
import com.bynexlabs.bankingbackendmock.DTO.settings.FinancialSettingsUpdateRequest;
import com.bynexlabs.bankingbackendmock.constant.AuditAction;
import com.bynexlabs.bankingbackendmock.constant.AuditTargetType;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.constant.FeeType;
import com.bynexlabs.bankingbackendmock.exception.BadRequestException;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.store.MockDataStore;
import com.bynexlabs.bankingbackendmock.store.SettingsRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * GET and PUT /api/v1/financial-settings, as bankingbackend's FinancialSettingsService: the same
 * checks, messages and codes, the version check, the audit entry with old and new values, and the
 * configured flag set by the first save.
 */
@Service
@RequiredArgsConstructor
public class FinancialSettingsMockService {

    private static final BigDecimal MAX_PERCENTAGE = new BigDecimal("100");
    private static final String SETTINGS_TARGET = "financial";

    private final MockDataStore store;
    private final AuditMockService auditService;
    private final Clock clock;

    public FinancialSettingsResponse getSettings() {
        return store.locked(() -> toResponse(store.getSettings()));
    }

    /** Whether a manager has saved the settings; FinancialSettingsGate holds other changes back until then. */
    public boolean isConfigured() {
        return store.locked(() -> store.getSettings().isConfigured());
    }

    /** Replaces every setting. A version that no longer matches is 409 SETTINGS_CHANGED. */
    public FinancialSettingsResponse updateSettings(FinancialSettingsUpdateRequest request, String editorStaffId) {
        requireConsistent(request);
        return store.locked(() -> {
            SettingsRecord settings = store.getSettings();
            if (!Objects.equals(settings.getVersion(), request.getVersion())) {
                throw new ConflictException(ErrorCode.SETTINGS_CHANGED,
                        "The settings were changed by someone else. Reload them and try again.");
            }
            List<String> changes = changesBetween(settings, request);
            // Saving without changes changes nothing, except that the first save always counts.
            if (changes.isEmpty() && settings.isConfigured()) {
                return toResponse(settings);
            }
            apply(settings, request, editorStaffId);
            auditService.record(editorStaffId, AuditAction.FINANCIAL_SETTINGS_UPDATED, AuditTargetType.SETTINGS,
                    SETTINGS_TARGET, String.join("; ", changes));
            return toResponse(settings);
        });
    }

    /**
     * POST /mock/v1/financial-settings/empty: the settings as a new credit union's backend starts
     * them (V54: numbers 0, fee choices null, not configured), so an app can be tested against
     * 409 FINANCIAL_SETTINGS_NOT_SET. A manager's save sets them again.
     */
    public FinancialSettingsResponse empty() {
        return store.locked(() -> {
            SettingsRecord settings = store.getSettings();
            settings.setInitialShareAmount(BigDecimal.ZERO);
            settings.setMinFirstDeposit(BigDecimal.ZERO);
            settings.setWithdrawalMinBalance(BigDecimal.ZERO);
            settings.setWithdrawalDailyLimit(BigDecimal.ZERO);
            settings.setWithdrawalFeeEnabled(null);
            settings.setWithdrawalFeeType(null);
            settings.setWithdrawalFeeValue(BigDecimal.ZERO);
            settings.setLoanMinMembershipMonths(0);
            settings.setUpdatedAt(null);
            settings.setUpdatedBy(null);
            settings.setConfigured(false);
            settings.setVersion(settings.getVersion() + 1);
            return toResponse(settings);
        });
    }

    private static void requireConsistent(FinancialSettingsUpdateRequest request) {
        // The share purchase comes out of the first deposit, so the minimum has to cover it.
        if (request.getMinFirstDeposit().compareTo(request.getInitialShareAmount()) < 0) {
            throw new BadRequestException(ErrorCode.MIN_FIRST_DEPOSIT_BELOW_SHARE_AMOUNT,
                    "The minimum first deposit can't be less than the initial share amount");
        }
        if (request.getWithdrawalFeeType() == FeeType.PERCENTAGE
                && request.getWithdrawalFeeValue().compareTo(MAX_PERCENTAGE) > 0) {
            throw new BadRequestException(ErrorCode.WITHDRAWAL_FEE_PERCENT_TOO_HIGH,
                    "A percentage withdrawal fee can't be more than 100");
        }
    }

    private static List<String> changesBetween(SettingsRecord settings, FinancialSettingsUpdateRequest request) {
        List<String> changes = new ArrayList<>();
        track(changes, "initialShareAmount", settings.getInitialShareAmount(), request.getInitialShareAmount());
        track(changes, "minFirstDeposit", settings.getMinFirstDeposit(), request.getMinFirstDeposit());
        track(changes, "withdrawalMinBalance", settings.getWithdrawalMinBalance(), request.getWithdrawalMinBalance());
        track(changes, "withdrawalDailyLimit", settings.getWithdrawalDailyLimit(), request.getWithdrawalDailyLimit());
        track(changes, "withdrawalFeeEnabled", settings.getWithdrawalFeeEnabled(), request.getWithdrawalFeeEnabled());
        track(changes, "withdrawalFeeType", settings.getWithdrawalFeeType(), request.getWithdrawalFeeType());
        track(changes, "withdrawalFeeValue", settings.getWithdrawalFeeValue(), request.getWithdrawalFeeValue());
        track(changes, "loanMinMembershipMonths", settings.getLoanMinMembershipMonths(),
                request.getLoanMinMembershipMonths());
        return changes;
    }

    private void apply(SettingsRecord settings, FinancialSettingsUpdateRequest request, String editorStaffId) {
        settings.setInitialShareAmount(request.getInitialShareAmount());
        settings.setMinFirstDeposit(request.getMinFirstDeposit());
        settings.setWithdrawalMinBalance(request.getWithdrawalMinBalance());
        settings.setWithdrawalDailyLimit(request.getWithdrawalDailyLimit());
        settings.setWithdrawalFeeEnabled(request.getWithdrawalFeeEnabled());
        settings.setWithdrawalFeeType(request.getWithdrawalFeeType());
        settings.setWithdrawalFeeValue(request.getWithdrawalFeeValue());
        settings.setLoanMinMembershipMonths(request.getLoanMinMembershipMonths());
        settings.setUpdatedAt(clock.instant());
        settings.setUpdatedBy(editorStaffId);
        settings.setConfigured(true);
        settings.setVersion(settings.getVersion() + 1);
    }

    private static void track(List<String> changes, String field, Object oldValue, Object newValue) {
        boolean same = oldValue instanceof BigDecimal oldAmount && newValue instanceof BigDecimal newAmount
                ? oldAmount.compareTo(newAmount) == 0
                : Objects.equals(oldValue, newValue);
        if (!same) {
            changes.add(field + " " + plain(oldValue) + " -> " + plain(newValue));
        }
    }

    private static String plain(Object value) {
        return value instanceof BigDecimal amount ? amount.stripTrailingZeros().toPlainString() : String.valueOf(value);
    }

    private static FinancialSettingsResponse toResponse(SettingsRecord settings) {
        return new FinancialSettingsResponse(settings.getInitialShareAmount(), settings.getMinFirstDeposit(),
                settings.getWithdrawalMinBalance(), settings.getWithdrawalDailyLimit(),
                settings.getWithdrawalFeeEnabled(), settings.getWithdrawalFeeType(), settings.getWithdrawalFeeValue(),
                settings.getLoanMinMembershipMonths(), settings.getVersion(), settings.getUpdatedAt(),
                settings.getUpdatedBy(), settings.isConfigured());
    }
}
