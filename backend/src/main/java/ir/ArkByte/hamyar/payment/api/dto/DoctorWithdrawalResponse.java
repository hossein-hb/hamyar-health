package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.payment.domain.DoctorWithdrawal;

public record DoctorWithdrawalResponse(
        Long id,
        BigDecimal amount,
        String status,
        String currency,
        String executionMode,
        String maskedCardNumber,
        String maskedIban,
        BigDecimal availableBalanceAfter,
        BigDecimal outstandingDebtAfter,
        Instant createdAt,
        Instant completedAt) {

    public static DoctorWithdrawalResponse from(DoctorWithdrawal withdrawal) {
        return new DoctorWithdrawalResponse(withdrawal.getId(), withdrawal.getAmount(),
                withdrawal.getStatus().name(), withdrawal.getCurrency(), withdrawal.getExecutionMode(),
                withdrawal.getMaskedCardNumber(), withdrawal.getMaskedIban(),
                withdrawal.getAvailableBalanceAfter(), withdrawal.getOutstandingDebtAfter(),
                withdrawal.getCreatedAt(), withdrawal.getCompletedAt());
    }
}
