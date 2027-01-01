package ir.ArkByte.hamyar.wallet.mapper;

import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.wallet.api.dto.DoctorWalletResponse;
import ir.ArkByte.hamyar.wallet.api.dto.DoctorWalletTransactionResponse;
import org.springframework.stereotype.Component;

@Component
public class DoctorWalletMapper {

    private static final String SIMULATED = "SIMULATED";
    private static final String COMPLETED = "COMPLETED";

    public DoctorWalletResponse toWallet(DoctorFinancialAccount account) {
        return new DoctorWalletResponse(account.getId(), account.getDoctor().getId(),
                account.getAvailableBalance(), account.getOutstandingDebt(), account.getCurrency(),
                SIMULATED, account.getCreatedAt(), account.getUpdatedAt());
    }

    public DoctorWalletTransactionResponse toTransaction(DoctorFinancialTransaction transaction) {
        return new DoctorWalletTransactionResponse(
                transaction.getId(),
                transaction.getTransactionType().name(),
                directionOf(transaction.getTransactionType()),
                transaction.getAmount(),
                transaction.getAvailableBalanceAfter(),
                transaction.getOutstandingDebtAfter(),
                transaction.getCurrency(),
                COMPLETED,
                transaction.getReferenceType(),
                transaction.getReferenceId(),
                transaction.getAppointment() == null ? null : transaction.getAppointment().getId(),
                transaction.getPayment() == null ? null : transaction.getPayment().getId(),
                transaction.getWithdrawal() == null ? null : transaction.getWithdrawal().getId(),
                transaction.getCreatedAt(),
                SIMULATED);
    }

    private static String directionOf(DoctorFinancialTransaction.Type type) {
        return switch (type) {
            case APPOINTMENT_EARNING, CANCELLATION_COMPENSATION -> "CREDIT";
            case CANCELLATION_PENALTY, EARNING_REVERSAL, WITHDRAWAL -> "DEBIT";
            case DEBT_CREATED -> "DEBT_INCREASE";
            case DEBT_REPAID -> "DEBT_DECREASE";
        };
    }
}
