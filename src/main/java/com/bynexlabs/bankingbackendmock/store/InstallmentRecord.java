package com.bynexlabs.bankingbackendmock.store;

import com.bynexlabs.bankingbackendmock.constant.ScheduleStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One monthly installment of a loan: totals only (borrowed money plus interest). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InstallmentRecord {

    private int number;
    private LocalDate dueDate;
    private BigDecimal amount;
    private BigDecimal paid;
    private ScheduleStatus status;

    public BigDecimal remaining() {
        return amount.subtract(paid);
    }
}
