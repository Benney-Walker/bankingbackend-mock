package com.bynexlabs.bankingbackendmock.service;

import com.bynexlabs.bankingbackendmock.DTO.settings.FinancialSettingsResponse;
import com.bynexlabs.bankingbackendmock.DTO.settings.FinancialSettingsUpdateRequest;
import com.bynexlabs.bankingbackendmock.constant.ErrorCode;
import com.bynexlabs.bankingbackendmock.exception.ConflictException;
import com.bynexlabs.bankingbackendmock.store.MockDataSeeder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The financial settings as bankingbackend keeps them: the version check, and the first save after emptying. */
@SpringBootTest
class FinancialSettingsFlowTest {

    @Autowired
    private MockDataSeeder seeder;
    @Autowired
    private FinancialSettingsMockService settingsService;

    @BeforeEach
    void freshSeed() {
        seeder.reseed();
    }

    @Test
    void seededSettingsAreSetAndAStaleVersionIsRefused() {
        FinancialSettingsResponse seeded = settingsService.getSettings();
        FinancialSettingsUpdateRequest stale = requestFrom(seeded, seeded.version() - 1);

        assertThat(seeded.configured()).isTrue();
        assertThat(settingsService.isConfigured()).isTrue();
        assertThatThrownBy(() -> settingsService.updateSettings(stale, MockDataSeeder.ADMIN_ID))
                .isInstanceOf(ConflictException.class)
                .extracting("code")
                .isEqualTo(ErrorCode.SETTINGS_CHANGED);
    }

    @Test
    void emptiedSettingsAreSetAgainByTheFirstSave() {
        FinancialSettingsResponse seeded = settingsService.getSettings();
        FinancialSettingsResponse emptied = settingsService.empty();
        FinancialSettingsResponse saved = settingsService.updateSettings(requestFrom(seeded, emptied.version()),
                MockDataSeeder.ADMIN_ID);

        assertThat(emptied.configured()).isFalse();
        assertThat(emptied.withdrawalFeeEnabled()).isNull();
        assertThat(emptied.withdrawalFeeType()).isNull();
        assertThat(saved.configured()).isTrue();
        assertThat(saved.version()).isEqualTo(emptied.version() + 1);
        assertThat(saved.updatedBy()).isEqualTo(MockDataSeeder.ADMIN_ID);
    }

    private static FinancialSettingsUpdateRequest requestFrom(FinancialSettingsResponse settings, long version) {
        return FinancialSettingsUpdateRequest.builder()
                .initialShareAmount(settings.initialShareAmount())
                .minFirstDeposit(settings.minFirstDeposit())
                .withdrawalMinBalance(settings.withdrawalMinBalance())
                .withdrawalDailyLimit(settings.withdrawalDailyLimit())
                .withdrawalFeeEnabled(settings.withdrawalFeeEnabled())
                .withdrawalFeeType(settings.withdrawalFeeType())
                .withdrawalFeeValue(settings.withdrawalFeeValue())
                .loanMinMembershipMonths(settings.loanMinMembershipMonths())
                .version(version)
                .build();
    }
}
