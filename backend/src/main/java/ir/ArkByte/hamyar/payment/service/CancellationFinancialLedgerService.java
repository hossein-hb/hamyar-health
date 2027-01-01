package ir.ArkByte.hamyar.payment.service;

import java.math.BigDecimal;
import java.util.List;

import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.payment.domain.AppointmentCancellation;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentAllocation;
import ir.ArkByte.hamyar.payment.domain.PaymentAllocationType;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.RefundRequest;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialTransaction;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentAllocationRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialTransactionRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Posts cancellation penalties and refund compensations into the existing independent ledgers.
 * Financial account locks use one order everywhere: doctor row/account, then platform account.
 */
@Service
public class CancellationFinancialLedgerService {

    private static final short PLATFORM_ACCOUNT_ID = 1;
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final DoctorRepository doctors;
    private final DoctorFinancialAccountRepository doctorAccounts;
    private final DoctorFinancialTransactionRepository doctorTransactions;
    private final PlatformFinancialAccountRepository platformAccounts;
    private final PlatformFinancialTransactionRepository platformTransactions;
    private final PaymentAllocationRepository allocations;

    public CancellationFinancialLedgerService(DoctorRepository doctors,
            DoctorFinancialAccountRepository doctorAccounts,
            DoctorFinancialTransactionRepository doctorTransactions,
            PlatformFinancialAccountRepository platformAccounts,
            PlatformFinancialTransactionRepository platformTransactions,
            PaymentAllocationRepository allocations) {
        this.doctors = doctors;
        this.doctorAccounts = doctorAccounts;
        this.doctorTransactions = doctorTransactions;
        this.platformAccounts = platformAccounts;
        this.platformTransactions = platformTransactions;
        this.allocations = allocations;
    }

    @Transactional
    public void assessDoctorCancellationPenalty(AppointmentCancellation cancellation) {
        BigDecimal penalty = cancellation.getDoctorPenaltyAmount();
        if (penalty.signum() <= 0) {
            return;
        }
        Long cancellationId = cancellation.getId();
        if (doctorTransactions.findByReferenceTypeAndReferenceIdAndTransactionType(
                "CANCELLATION", cancellationId, DoctorFinancialTransaction.Type.CANCELLATION_PENALTY)
                .isPresent()) {
            return;
        }

        DoctorFinancialAccount doctorAccount = doctorAccountForUpdate(cancellation.getAppointment().getDoctor().getId());
        BigDecimal chargedFromBalance = doctorAccount.getAvailableBalance().min(penalty);
        BigDecimal availableAfter = doctorAccount.getAvailableBalance().subtract(chargedFromBalance);
        BigDecimal debtCreated = penalty.subtract(chargedFromBalance);
        BigDecimal debtAfter = doctorAccount.getOutstandingDebt().add(debtCreated);
        doctorAccount.applyBalances(availableAfter, debtAfter);
        doctorAccounts.save(doctorAccount);
        doctorTransactions.save(new DoctorFinancialTransaction(doctorAccount, cancellation.getPayment(),
                cancellation.getAppointment(), DoctorFinancialTransaction.Type.CANCELLATION_PENALTY,
                penalty, availableAfter, debtAfter, "CANCELLATION", cancellationId));
        if (debtCreated.signum() > 0) {
            doctorTransactions.save(new DoctorFinancialTransaction(doctorAccount, cancellation.getPayment(),
                    cancellation.getAppointment(), DoctorFinancialTransaction.Type.DEBT_CREATED,
                    debtCreated, availableAfter, debtAfter, "CANCELLATION", cancellationId));
        }

        if (chargedFromBalance.signum() > 0) {
            PlatformFinancialAccount platform = platformAccountForUpdate();
            BigDecimal platformAfter = platform.getBalance().add(chargedFromBalance);
            platform.applyBalance(platformAfter);
            platformAccounts.save(platform);
            platformTransactions.save(new PlatformFinancialTransaction(platform, cancellation.getPayment(),
                    cancellation.getAppointment(), PlatformFinancialTransaction.Type.DOCTOR_CANCELLATION_PENALTY,
                    chargedFromBalance, platformAfter, "CANCELLATION", cancellationId));
        }
    }

    /** Reverses the original appointment split only after its refund is completed. */
    @Transactional
    public void finalizeRefund(Payment payment, AppointmentCancellation cancellation, Long refundId) {
        finalizeCancellation(payment, cancellation, "REFUND", refundId);
    }

    /**
     * Reverses the original appointment split proportionally as each refund request completes.
     * Cumulative targets are based on the payment's total completed refunds, so partial requests
     * and rounding remain consistent without touching the original payment row values.
     */
    @Transactional
    public void finalizeRefundRequest(Payment payment, RefundRequest request) {
        if (!allocations.existsByPaymentId(payment.getId())) {
            return;
        }
        Long referenceId = request.getId();
        boolean alreadyReversed = doctorTransactions.findByReferenceTypeAndReferenceIdAndTransactionType(
                "REFUND_REQUEST", referenceId, DoctorFinancialTransaction.Type.EARNING_REVERSAL)
                .isPresent()
                || platformTransactions.findByReferenceTypeAndReferenceIdAndTransactionType(
                        "REFUND_REQUEST", referenceId,
                        PlatformFinancialTransaction.Type.COMMISSION_REVERSAL).isPresent();
        if (alreadyReversed) {
            return;
        }

        BigDecimal captured = payment.getCapturedAmount();
        BigDecimal totalRefunded = payment.getAmountRefunded();
        if (captured == null || captured.signum() <= 0
                || totalRefunded == null || totalRefunded.signum() <= 0) {
            return;
        }

        List<PaymentAllocation> paymentAllocations = allocations.findByPaymentId(payment.getId());
        PaymentAllocation doctorAllocation = paymentAllocations.stream()
                .filter(a -> a.getAllocationType() == PaymentAllocationType.DOCTOR_EARNING)
                .findFirst().orElse(null);
        BigDecimal doctorOriginal = doctorAllocation == null ? ZERO : doctorAllocation.getAmount();
        BigDecimal platformOriginal = paymentAllocations.stream()
                .filter(a -> a.getAllocationType() == PaymentAllocationType.HAMYAR_COMMISSION)
                .map(PaymentAllocation::getAmount).findFirst().orElse(ZERO);

        BigDecimal alreadyDoctor = zero(doctorTransactions.sumAmountByPaymentIdAndType(
                payment.getId(), DoctorFinancialTransaction.Type.EARNING_REVERSAL));
        BigDecimal targetDoctor = proportional(doctorOriginal, totalRefunded, captured)
                .min(doctorOriginal);
        BigDecimal deltaDoctor = targetDoctor.subtract(alreadyDoctor).max(ZERO)
                .min(doctorOriginal.subtract(alreadyDoctor).max(ZERO));

        BigDecimal alreadyPlatform = zero(platformTransactions.sumAmountByPaymentIdAndType(
                payment.getId(), PlatformFinancialTransaction.Type.COMMISSION_REVERSAL));
        BigDecimal targetPlatform = proportional(platformOriginal, totalRefunded, captured)
                .min(platformOriginal);
        BigDecimal deltaPlatform = targetPlatform.subtract(alreadyPlatform).max(ZERO)
                .min(platformOriginal.subtract(alreadyPlatform).max(ZERO));

        BigDecimal recoveredOriginal = debtRecoveredFrom(doctorAllocation, payment);
        BigDecimal alreadyDebtReversal = zero(platformTransactions.sumAmountByPaymentIdAndType(
                payment.getId(), PlatformFinancialTransaction.Type.REFUND_REVERSAL));
        BigDecimal targetDebtReversal = proportional(recoveredOriginal, totalRefunded, captured)
                .min(recoveredOriginal);
        BigDecimal deltaDebtReversal = targetDebtReversal.subtract(alreadyDebtReversal).max(ZERO)
                .min(recoveredOriginal.subtract(alreadyDebtReversal).max(ZERO))
                .min(deltaDoctor);

        if (deltaDoctor.signum() <= 0 && deltaPlatform.signum() <= 0
                && deltaDebtReversal.signum() <= 0) {
            return;
        }

        DoctorFinancialAccount doctorAccount = deltaDoctor.signum() > 0
                ? doctorAccountForUpdate(payment.getDoctor().getId()) : null;
        PlatformFinancialAccount platformAccount = deltaPlatform.signum() > 0
                || deltaDebtReversal.signum() > 0 ? platformAccountForUpdate() : null;

        if (deltaPlatform.signum() > 0) {
            if (platformAccount.getBalance().compareTo(deltaPlatform) < 0) {
                throw new IllegalStateException("Platform balance is insufficient to post the refund reversal");
            }
            BigDecimal platformAfter = platformAccount.getBalance().subtract(deltaPlatform);
            platformAccount.applyBalance(platformAfter);
            platformAccounts.save(platformAccount);
            platformTransactions.save(new PlatformFinancialTransaction(platformAccount, payment,
                    request.getAppointment(),
                    PlatformFinancialTransaction.Type.COMMISSION_REVERSAL,
                    deltaPlatform, platformAfter, "REFUND_REQUEST", referenceId));
        }
        if (deltaDebtReversal.signum() > 0) {
            if (platformAccount.getBalance().compareTo(deltaDebtReversal) < 0) {
                throw new IllegalStateException(
                        "Platform balance is insufficient to reverse recovered doctor debt");
            }
            BigDecimal platformAfter = platformAccount.getBalance().subtract(deltaDebtReversal);
            platformAccount.applyBalance(platformAfter);
            platformAccounts.save(platformAccount);
            platformTransactions.save(new PlatformFinancialTransaction(platformAccount, payment,
                    request.getAppointment(), PlatformFinancialTransaction.Type.REFUND_REVERSAL,
                    deltaDebtReversal, platformAfter, "DEBT_COLLECTION_REVERSAL", referenceId));
        }

        if (deltaDoctor.signum() > 0) {
            DoctorFinancialAccount account = doctorAccount;
            BigDecimal availablePart = deltaDoctor.subtract(deltaDebtReversal).max(ZERO);
            BigDecimal debited = account.getAvailableBalance().min(availablePart);
            BigDecimal shortfall = availablePart.subtract(debited);
            BigDecimal debtIncrease = deltaDebtReversal.add(shortfall);
            BigDecimal availableAfter = account.getAvailableBalance().subtract(debited);
            BigDecimal debtAfter = account.getOutstandingDebt().add(debtIncrease);
            account.applyBalances(availableAfter, debtAfter);
            doctorAccounts.save(account);
            doctorTransactions.save(new DoctorFinancialTransaction(account, payment,
                    request.getAppointment(), DoctorFinancialTransaction.Type.EARNING_REVERSAL,
                    deltaDoctor, availableAfter, debtAfter, "REFUND_REQUEST", referenceId));
            if (debtIncrease.signum() > 0) {
                doctorTransactions.save(new DoctorFinancialTransaction(account, payment,
                        request.getAppointment(), DoctorFinancialTransaction.Type.DEBT_CREATED,
                        debtIncrease, availableAfter, debtAfter, "REFUND_REQUEST", referenceId));
            }
        }
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    private static BigDecimal proportional(BigDecimal original, BigDecimal part, BigDecimal total) {
        if (original == null || original.signum() <= 0) {
            return ZERO;
        }
        return original.multiply(part).divide(total, 2, java.math.RoundingMode.HALF_UP);
    }

    @Transactional
    public void finalizeCancellationWithoutRefund(Payment payment, AppointmentCancellation cancellation) {
        finalizeCancellation(payment, cancellation, "CANCELLATION", cancellation.getId());
    }

    private void finalizeCancellation(Payment payment, AppointmentCancellation cancellation,
                                     String referenceType, Long referenceId) {
        if (!allocations.existsByPaymentId(payment.getId())) {
            return;
        }
        if (doctorTransactions.findByReferenceTypeAndReferenceIdAndTransactionType(
                referenceType, referenceId, DoctorFinancialTransaction.Type.EARNING_REVERSAL).isPresent()) {
            return;
        }

        List<PaymentAllocation> paymentAllocations = allocations.findByPaymentId(payment.getId());
        PaymentAllocation doctorAllocation = paymentAllocations.stream()
                .filter(a -> a.getAllocationType() == PaymentAllocationType.DOCTOR_EARNING)
                .findFirst().orElse(null);
        BigDecimal doctorAmount = doctorAllocation == null ? ZERO : doctorAllocation.getAmount();
        BigDecimal platformAmount = paymentAllocations.stream()
                .filter(a -> a.getAllocationType() == PaymentAllocationType.HAMYAR_COMMISSION)
                .map(PaymentAllocation::getAmount).findFirst().orElse(ZERO);
        BigDecimal previouslyRepaidDebt = debtRecoveredFrom(doctorAllocation, payment);

        DoctorFinancialAccount doctorAccount = doctorAmount.signum() > 0
                || cancellation.getDoctorPenaltyShareAmount().signum() > 0
                ? doctorAccountForUpdate(payment.getDoctor().getId()) : null;
        PlatformFinancialAccount platformAccount = platformAmount.signum() > 0
                || previouslyRepaidDebt.signum() > 0
                || cancellation.getHamyarPenaltyAmount().signum() > 0
                ? platformAccountForUpdate() : null;

        if (platformAmount.signum() > 0) {
            if (platformAccount.getBalance().compareTo(platformAmount) < 0) {
                throw new IllegalStateException("Platform balance is insufficient to post the refund reversal");
            }
            BigDecimal platformAfter = platformAccount.getBalance().subtract(platformAmount);
            platformAccount.applyBalance(platformAfter);
            platformAccounts.save(platformAccount);
            platformTransactions.save(new PlatformFinancialTransaction(platformAccount, payment,
                    cancellation.getAppointment(), PlatformFinancialTransaction.Type.COMMISSION_REVERSAL,
                    platformAmount, platformAfter, referenceType, referenceId));
        }
        if (previouslyRepaidDebt.signum() > 0) {
            if (platformAccount.getBalance().compareTo(previouslyRepaidDebt) < 0) {
                throw new IllegalStateException("Platform balance is insufficient to reverse recovered doctor debt");
            }
            BigDecimal platformAfter = platformAccount.getBalance().subtract(previouslyRepaidDebt);
            platformAccount.applyBalance(platformAfter);
            platformAccounts.save(platformAccount);
            platformTransactions.save(new PlatformFinancialTransaction(platformAccount, payment,
                    cancellation.getAppointment(), PlatformFinancialTransaction.Type.REFUND_REVERSAL,
                    previouslyRepaidDebt, platformAfter, "DEBT_COLLECTION_REVERSAL", referenceId));
        }

        if (doctorAmount.signum() > 0) {
            DoctorFinancialAccount account = doctorAccount;
            BigDecimal originallyAvailable = doctorAmount.subtract(previouslyRepaidDebt).max(ZERO);
            BigDecimal debited = account.getAvailableBalance().min(originallyAvailable);
            BigDecimal shortfall = originallyAvailable.subtract(debited);
            BigDecimal availableAfter = account.getAvailableBalance().subtract(debited);
            BigDecimal debtAfter = account.getOutstandingDebt().add(previouslyRepaidDebt).add(shortfall);
            account.applyBalances(availableAfter, debtAfter);
            doctorAccounts.save(account);
            doctorTransactions.save(new DoctorFinancialTransaction(account, payment,
                    cancellation.getAppointment(), DoctorFinancialTransaction.Type.EARNING_REVERSAL,
                    doctorAmount, availableAfter, debtAfter, referenceType, referenceId));
            BigDecimal debtCreated = previouslyRepaidDebt.add(shortfall);
            if (debtCreated.signum() > 0) {
                doctorTransactions.save(new DoctorFinancialTransaction(account, payment,
                        cancellation.getAppointment(), DoctorFinancialTransaction.Type.DEBT_CREATED,
                        debtCreated, availableAfter, debtAfter, referenceType, referenceId));
            }
        }

        if (cancellation.getPatientPenaltyAmount().signum() > 0) {
            creditPatientPenalty(cancellation, doctorAccount, platformAccount);
        }
    }

    private BigDecimal debtRecoveredFrom(PaymentAllocation allocation, Payment payment) {
        if (allocation == null) {
            return ZERO;
        }
        BigDecimal recovered = doctorTransactions.sumBySourceAllocationAndType(allocation,
                DoctorFinancialTransaction.Type.DEBT_REPAID);
        if (recovered == null || recovered.signum() == 0) {
            recovered = doctorTransactions.sumLegacyPaymentDebtRecovery(payment.getId(),
                    DoctorFinancialTransaction.Type.DEBT_REPAID);
        }
        return recovered == null ? ZERO : recovered;
    }

    private void creditPatientPenalty(AppointmentCancellation cancellation,
                                      DoctorFinancialAccount doctorAccount,
                                      PlatformFinancialAccount platformAccount) {
        BigDecimal doctorCredit = cancellation.getDoctorPenaltyShareAmount();
        if (doctorCredit.signum() > 0) {
            DoctorFinancialAccount account = doctorAccount;
            BigDecimal debtPaid = account.getOutstandingDebt().min(doctorCredit);
            BigDecimal debtAfter = account.getOutstandingDebt().subtract(debtPaid);
            BigDecimal availableAfter = account.getAvailableBalance().add(doctorCredit.subtract(debtPaid));
            account.applyBalances(availableAfter, debtAfter);
            doctorAccounts.save(account);
            doctorTransactions.save(new DoctorFinancialTransaction(account, cancellation.getPayment(),
                    cancellation.getAppointment(), DoctorFinancialTransaction.Type.CANCELLATION_COMPENSATION,
                    doctorCredit, availableAfter, debtAfter, "CANCELLATION", cancellation.getId()));
            if (debtPaid.signum() > 0) {
                doctorTransactions.save(new DoctorFinancialTransaction(account, cancellation.getPayment(),
                        cancellation.getAppointment(), DoctorFinancialTransaction.Type.DEBT_REPAID,
                        debtPaid, availableAfter, debtAfter, "CANCELLATION", cancellation.getId()));
                PlatformFinancialAccount platform = platformAccount != null
                        ? platformAccount : platformAccountForUpdate();
                BigDecimal platformAfter = platform.getBalance().add(debtPaid);
                platform.applyBalance(platformAfter);
                platformAccounts.save(platform);
                platformTransactions.save(new PlatformFinancialTransaction(platform,
                        cancellation.getPayment(), cancellation.getAppointment(),
                        PlatformFinancialTransaction.Type.DOCTOR_CANCELLATION_PENALTY,
                        debtPaid, platformAfter, "CANCELLATION_DEBT_COLLECTION", cancellation.getId()));
            }
        }

        BigDecimal platformCredit = cancellation.getHamyarPenaltyAmount();
        if (platformCredit.signum() > 0 && platformTransactions
                .findByReferenceTypeAndReferenceIdAndTransactionType("CANCELLATION", cancellation.getId(),
                        PlatformFinancialTransaction.Type.CANCELLATION_PENALTY).isEmpty()) {
            BigDecimal balanceAfter = platformAccount.getBalance().add(platformCredit);
            platformAccount.applyBalance(balanceAfter);
            platformAccounts.save(platformAccount);
            platformTransactions.save(new PlatformFinancialTransaction(platformAccount, cancellation.getPayment(),
                    cancellation.getAppointment(), PlatformFinancialTransaction.Type.CANCELLATION_PENALTY,
                    platformCredit, balanceAfter, "CANCELLATION", cancellation.getId()));
        }
    }

    private DoctorFinancialAccount doctorAccountForUpdate(Long doctorId) {
        var doctor = doctors.findByIdForUpdate(doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("پروفایل پزشک یافت نشد"));
        return doctorAccounts.findByDoctorIdForUpdate(doctorId)
                .orElseGet(() -> doctorAccounts.saveAndFlush(new DoctorFinancialAccount(doctor)));
    }

    private PlatformFinancialAccount platformAccountForUpdate() {
        return platformAccounts.findByIdForUpdate(PLATFORM_ACCOUNT_ID)
                .orElseThrow(() -> new IllegalStateException("Hamyar platform account is not initialized"));
    }
}
