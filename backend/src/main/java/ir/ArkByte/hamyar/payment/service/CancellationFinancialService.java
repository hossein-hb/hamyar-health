package ir.ArkByte.hamyar.payment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.payment.domain.AppointmentCancellation;
import ir.ArkByte.hamyar.payment.domain.CancellationActor;
import ir.ArkByte.hamyar.payment.domain.CancellationPolicy;
import ir.ArkByte.hamyar.payment.domain.CancellationPolicyRule;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import ir.ArkByte.hamyar.payment.repository.AppointmentCancellationRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.wallet.service.WalletService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records cancellation terms and reserves any refundable collection; it never calls a gateway. */
@Service
public class CancellationFinancialService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final List<PaymentStatus> REFUNDABLE_STATES = List.of(
            PaymentStatus.APPROVED, PaymentStatus.PARTIALLY_REFUNDED, PaymentStatus.PENDING);

    private final AppointmentCancellationRepository cancellations;
    private final PaymentRepository payments;
    private final RefundTransactionRepository refunds;
    private final CancellationPolicyService policies;
    private final CancellationFinancialLedgerService financialLedgers;
    private final AuditService auditService;
    private final WalletService walletService;

    public CancellationFinancialService(AppointmentCancellationRepository cancellations,
                                        PaymentRepository payments,
                                        RefundTransactionRepository refunds,
                                        CancellationPolicyService policies,
                                        CancellationFinancialLedgerService financialLedgers,
                                        AuditService auditService, WalletService walletService) {
        this.cancellations = cancellations;
        this.payments = payments;
        this.refunds = refunds;
        this.policies = policies;
        this.financialLedgers = financialLedgers;
        this.auditService = auditService;
        this.walletService = walletService;
    }

    @Transactional
    public AppointmentCancellation recordCancellation(Appointment appointment, CancellationActor actor,
                                                       User actorUser, String reason, Instant now) {
        return record(appointment, actor, actorUser, reason, now, null, null);
    }

    @Transactional
    public AppointmentCancellation recordDoctorExemption(Appointment appointment, User approvingAdmin,
                                                          String reason, Instant now) {
        if (reason == null || reason.isBlank() || reason.trim().length() > 500) {
            throw new BusinessRuleViolationException("دلیل معافیت اضطراری الزامی و حداکثر ۵۰۰ نویسه است");
        }
        if (approvingAdmin == null || approvingAdmin.getRole() == null
                || approvingAdmin.getRole().getName() != ir.ArkByte.hamyar.user.domain.RoleName.ADMIN) {
            throw new ir.ArkByte.hamyar.common.exception.ForbiddenOperationException(
                    "تأیید معافیت اضطراری فقط برای مدیر مجاز است");
        }
        User doctorUser = appointment.getDoctor().getUser();
        if (doctorUser == null || doctorUser.getRole() == null
                || doctorUser.getRole().getName() != ir.ArkByte.hamyar.user.domain.RoleName.DOCTOR
                || doctorUser.getId().equals(approvingAdmin.getId())) {
            throw new ir.ArkByte.hamyar.common.exception.ForbiddenOperationException(
                    "معافیت اضطراری پزشک معتبر نیست");
        }
        return record(appointment, CancellationActor.DOCTOR, doctorUser, reason.trim(), now,
                approvingAdmin, reason.trim());
    }

    /** A collected appointment cannot be moved without an explicit financial decision. */
    @Transactional
    public void assertReschedulable(Appointment appointment) {
        List<Payment> appointmentPayments = payments.findAppointmentPaymentsForUpdate(appointment.getId(),
                PaymentPurpose.APPOINTMENT, List.of(PaymentStatus.PENDING, PaymentStatus.APPROVED,
                        PaymentStatus.PARTIALLY_REFUNDED, PaymentStatus.REFUNDED));
        boolean alreadyCollected = appointmentPayments.stream().anyMatch(payment ->
                payment.getStatus() == PaymentStatus.APPROVED
                        || payment.getStatus() == PaymentStatus.PARTIALLY_REFUNDED
                        || payment.getStatus() == PaymentStatus.REFUNDED
                        || payment.getAmountRefunded().signum() > 0
                        || payment.getRefundReservedAmount().signum() > 0);
        if (alreadyCollected) {
            throw ConflictException.invalidState(
                    "پس از وصول یا بازپرداخت پرداخت، جابه‌جایی نوبت از این مسیر پشتیبانی نمی‌شود");
        }
    }

    /** Called by callback recovery after the appointment row has been locked. */
    @Transactional
    public RefundTransaction refundLateCollection(Payment payment, Appointment appointment, Instant now) {
        AppointmentCancellation cancellation = cancellations.findByAppointmentIdForUpdate(appointment.getId())
                .orElseGet(() -> cancellations.saveAndFlush(new AppointmentCancellation(appointment, payment,
                        CancellationActor.SYSTEM, null, null, null, null, ZERO, null, ZERO,
                        new BigDecimal("30.00"), new BigDecimal("70.00"), ZERO, ZERO,
                        payment.getAmount(), "Late gateway collection after appointment cancellation or expiry", null, null, null)));
        if (cancellation.getPayment() != null && !cancellation.getPayment().getId().equals(payment.getId())) {
            throw ConflictException.invalidState("لغو نوبت به پرداخت دیگری متصل است");
        }
        return enqueueRefund(payment, cancellation, payment.getAmount(), now);
    }

    private AppointmentCancellation record(Appointment appointment, CancellationActor actor,
                                           User actorUser, String reason, Instant now,
                                           User approvingAdmin, String exemptionReason) {
        if (cancellations.existsByAppointmentId(appointment.getId())) {
            throw ConflictException.invalidState("برای این نوبت قبلاً تصمیم لغو ثبت شده است");
        }
        List<Payment> candidates = payments.findAppointmentPaymentsForUpdate(appointment.getId(),
                PaymentPurpose.APPOINTMENT, REFUNDABLE_STATES);
        Payment payment = candidates.stream()
                .filter(candidate -> candidate.getStatus() == PaymentStatus.APPROVED
                        || candidate.getStatus() == PaymentStatus.PARTIALLY_REFUNDED)
                .findFirst()
                .orElseGet(() -> candidates.stream()
                        .filter(candidate -> candidate.getStatus() == PaymentStatus.PENDING)
                        .findFirst().orElse(null));

        CancellationPolicy policy = null;
        CancellationPolicyRule rule = null;
        BigDecimal patientRate = null;
        BigDecimal doctorRate = null;
        BigDecimal patientPenalty = ZERO;
        BigDecimal doctorPenalty = ZERO;
        BigDecimal hamyarPenalty = ZERO;
        BigDecimal doctorPenaltyShare = ZERO;
        BigDecimal hamyarShare = new BigDecimal("30.00");
        BigDecimal doctorShare = new BigDecimal("70.00");
        BigDecimal refundableAmount = ZERO;

        boolean collected = payment != null && (payment.getStatus() == PaymentStatus.APPROVED
                || payment.getStatus() == PaymentStatus.PARTIALLY_REFUNDED);
        if (payment != null && payment.getStatus() == PaymentStatus.PENDING) {
            // No funds were collected at decision time. A verified late capture is refunded separately.
            refundableAmount = ZERO;
        } else if (collected) {
            BigDecimal collectedRemainder = payment.getRefundableAmount();
            if (collectedRemainder.signum() < 0) {
                throw new IllegalStateException("Payment refund reservation exceeds collected amount");
            }
            if (actor != CancellationActor.SYSTEM && approvingAdmin == null) {
                policy = policies.activePolicy().orElseThrow(() -> new BusinessRuleViolationException(
                        "سیاست لغو نوبت فعال نیست؛ لغو مالی تا زمان پیکربندی مدیر غیرفعال است"));
                long minutes = Math.max(0, ChronoUnit.MINUTES.between(now, appointment.getStartAt()));
                rule = policies.selectedRule(policy, actor, minutes).orElseThrow(() ->
                        new BusinessRuleViolationException("برای زمان باقی‌مانده قاعده لغو فعالی وجود ندارد"));
                hamyarShare = policy.getHamyarPenaltyShareRate();
                doctorShare = policy.getDoctorPenaltyShareRate();
            }
            if (actor == CancellationActor.PATIENT && approvingAdmin == null) {
                patientRate = rule.getPenaltyRate();
                patientPenalty = percentage(collectedRemainder, patientRate);
                hamyarPenalty = percentage(patientPenalty, hamyarShare);
                doctorPenaltyShare = patientPenalty.subtract(hamyarPenalty);
            } else if (actor == CancellationActor.DOCTOR && approvingAdmin == null) {
                doctorRate = rule.getPenaltyRate();
                doctorPenalty = percentage(collectedRemainder, doctorRate);
            }
            refundableAmount = collectedRemainder.subtract(patientPenalty);
        }

        AppointmentCancellation cancellation = cancellations.saveAndFlush(new AppointmentCancellation(
                appointment, payment, actor, actorUser, policy,
                rule == null ? null : rule.getMinimumMinutesBefore(), patientRate, patientPenalty,
                doctorRate, doctorPenalty, hamyarShare, doctorShare, hamyarPenalty,
                doctorPenaltyShare, refundableAmount, reason, approvingAdmin, exemptionReason,
                approvingAdmin == null ? null : now));
        if (payment != null && payment.getFundingSource() == PaymentFundingSource.WALLET) {
            walletService.lockWalletForUpdate(payment.getUser().getId());
        }
        financialLedgers.assessDoctorCancellationPenalty(cancellation);
        if (collected && refundableAmount.signum() > 0) {
            enqueueRefund(payment, cancellation, refundableAmount, now);
        } else if (collected) {
            financialLedgers.finalizeCancellationWithoutRefund(payment, cancellation);
        }
        auditService.recordActor(approvingAdmin != null ? approvingAdmin.getId()
                : actorUser == null ? null : actorUser.getId());
        return cancellation;
    }

    private RefundTransaction enqueueRefund(Payment payment, AppointmentCancellation cancellation,
                                            BigDecimal amount, Instant now) {
        if (amount.signum() <= 0) {
            return null;
        }
        if (amount.compareTo(payment.getRefundableAmount()) > 0) {
            throw ConflictException.invalidState("مبلغ بازپرداخت از مبلغ وصول‌شده قابل بازپرداخت بیشتر است");
        }
        payment.reserveRefund(amount);
        payments.save(payment);
        String key = "CANCEL-" + cancellation.getId() + "-" + UUID.randomUUID();
        boolean walletFunded = payment.getFundingSource() == PaymentFundingSource.WALLET;
        RefundTransaction refund = refunds.saveAndFlush(new RefundTransaction(payment, cancellation,
                amount, key, now, walletFunded ? "WALLET" : "SIMULATED"));
        if (walletFunded) {
            payment.completeRefund(amount);
            refund.markWalletSucceeded(now);
            payments.save(payment);
            refunds.save(refund);
            walletService.credit(payment.getUser().getId(), amount, "APPOINTMENT_REFUND", refund.getId(),
                    "Wallet refund for cancelled appointment " + cancellation.getAppointment().getId());
            financialLedgers.finalizeRefund(payment, cancellation, refund.getId());
        }
        return refund;
    }

    private static BigDecimal percentage(BigDecimal amount, BigDecimal rate) {
        return amount.multiply(rate).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
    }
}
