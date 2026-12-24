package com.bynexlabs.bankingbackendmock.DTO.loan;

import com.bynexlabs.bankingbackendmock.constant.ApplicationStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * A loan application. guarantors is filled when one application is opened; loanId once approved.
 * Must be built inside a transaction (reads the member, branch and product).
 */
public record LoanApplicationResponse(UUID id, UUID memberId, String memberName, String branchName,
                                      Integer productId, String productName, BigDecimal requestedAmount,
                                      Integer termMonths, BigDecimal approvedAmount, String purpose,
                                      ApplicationStatus status, String rejectionReason, String appliedBy,
                                      String reviewedBy, LocalDateTime createdAt, LocalDateTime reviewedAt,
                                      List<LoanGuarantorResponse> guarantors, UUID loanId) {
}
