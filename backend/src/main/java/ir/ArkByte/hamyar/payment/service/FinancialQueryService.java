package ir.ArkByte.hamyar.payment.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;

import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.payment.api.dto.DoctorFinancialSummaryResponse;
import ir.ArkByte.hamyar.payment.api.dto.FinancialLedgerEntryResponse;
import ir.ArkByte.hamyar.payment.api.dto.PlatformFinancialSummaryResponse;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialTransaction;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class FinancialQueryService {

    private static final short PLATFORM_ACCOUNT_ID = 1;
    private static final Instant OPEN_START = Instant.EPOCH;
    private static final Instant OPEN_END = Instant.parse("9999-12-31T23:59:59Z");
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final Collection<PaymentStatus> CAPTURED_PAYMENT_STATUSES =
            List.of(PaymentStatus.APPROVED, PaymentStatus.PARTIALLY_REFUNDED,
                    PaymentStatus.REFUNDED);
    private static final Collection<PlatformFinancialTransaction.Type> PLATFORM_INCOME_TYPES =
            EnumSet.of(PlatformFinancialTransaction.Type.APPOINTMENT_COMMISSION,
                    PlatformFinancialTransaction.Type.CANCELLATION_PENALTY,
                    PlatformFinancialTransaction.Type.DOCTOR_CANCELLATION_PENALTY);
    private static final Collection<PlatformFinancialTransaction.Type> PLATFORM_REVERSAL_TYPES =
            EnumSet.of(PlatformFinancialTransaction.Type.COMMISSION_REVERSAL,
                    PlatformFinancialTransaction.Type.REFUND_REVERSAL);

    private final UserRepository users;
    private final DoctorRepository doctors;
    private final DoctorFinancialAccountRepository doctorAccounts;
    private final DoctorFinancialTransactionRepository doctorTransactions;
    private final PlatformFinancialAccountRepository platformAccounts;
    private final PlatformFinancialTransactionRepository platformTransactions;
    private final PaymentRepository payments;
    private final RefundTransactionRepository refunds;

    public FinancialQueryService(UserRepository users, DoctorRepository doctors,
                                 DoctorFinancialAccountRepository doctorAccounts,
                                 DoctorFinancialTransactionRepository doctorTransactions,
                                 PlatformFinancialAccountRepository platformAccounts,
                                 PlatformFinancialTransactionRepository platformTransactions,
                                 PaymentRepository payments,
                                 RefundTransactionRepository refunds) {
        this.users = users;
        this.doctors = doctors;
        this.doctorAccounts = doctorAccounts;
        this.doctorTransactions = doctorTransactions;
        this.platformAccounts = platformAccounts;
        this.platformTransactions = platformTransactions;
        this.payments = payments;
        this.refunds = refunds;
    }

    public DoctorFinancialSummaryResponse doctorSummary(Long userId) {
        requireRole(userId, RoleName.DOCTOR);
        var doctor = doctors.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("پروفایل پزشک یافت نشد"));
        DoctorFinancialAccount account = doctorAccounts.findByDoctorId(doctor.getId()).orElse(null);
        return account == null
                ? new DoctorFinancialSummaryResponse(doctor.getId(), ZERO, ZERO, "IRT", "SIMULATED")
                : new DoctorFinancialSummaryResponse(doctor.getId(), account.getAvailableBalance(),
                        account.getOutstandingDebt(), "IRT", "SIMULATED");
    }

    public PageResponse<FinancialLedgerEntryResponse> doctorLedger(Long userId, Pageable pageable) {
        requireRole(userId, RoleName.DOCTOR);
        return PageMapper.toPageResponse(doctorTransactions.findByAccountDoctorUserId(userId, pageable),
                FinancialQueryService::doctorEntry);
    }

    public PlatformFinancialSummaryResponse platformSummary(Long userId) {
        return platformSummary(userId, null, null);
    }

    /**
     * Platform financial overview. The balance is the persisted platform account snapshot; the
     * period indicators are aggregate reads over existing payment, refund and platform ledger rows.
     */
    public PlatformFinancialSummaryResponse platformSummary(Long userId, Instant from, Instant to) {
        requireRole(userId, RoleName.ADMIN);
        PlatformFinancialAccount account = platformAccounts.findById(PLATFORM_ACCOUNT_ID)
                .orElseThrow(() -> new IllegalStateException("Hamyar platform financial account is not initialized"));
        Instant start = from == null ? OPEN_START : from;
        Instant end = to == null ? OPEN_END : to;
        BigDecimal incoming = zeroIfNull(payments.sumCapturedAppointmentPaymentsBetween(
                CAPTURED_PAYMENT_STATUSES, start, end));
        BigDecimal refunded = zeroIfNull(refunds.sumSucceededRefundsBetween(start, end));
        BigDecimal revenue = zeroIfNull(platformTransactions.sumSignedRevenueBetween(
                PLATFORM_INCOME_TYPES, PLATFORM_REVERSAL_TYPES, start, end));
        return new PlatformFinancialSummaryResponse(account.getBalance(), "IRT", "SIMULATED",
                incoming, refunded, revenue);
    }

    public PageResponse<FinancialLedgerEntryResponse> platformLedger(Long userId, Pageable pageable) {
        return platformLedger(userId, null, null, pageable);
    }

    public PageResponse<FinancialLedgerEntryResponse> platformLedger(Long userId, Instant from,
                                                                     Instant to, Pageable pageable) {
        requireRole(userId, RoleName.ADMIN);
        Instant start = from == null ? OPEN_START : from;
        Instant end = to == null ? OPEN_END : to;
        return PageMapper.toPageResponse(
                platformTransactions.findInWindow(start, end, pageable),
                FinancialQueryService::platformEntry);
    }

    private void requireRole(Long userId, RoleName expected) {
        var user = users.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        if (user.getRole() == null || user.getRole().getName() != expected) {
            throw new ForbiddenOperationException("دسترسی به اطلاعات مالی مجاز نیست");
        }
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    private static FinancialLedgerEntryResponse doctorEntry(DoctorFinancialTransaction tx) {
        return new FinancialLedgerEntryResponse(tx.getId(), tx.getTransactionType().name(), tx.getAmount(),
                tx.getAvailableBalanceAfter(), tx.getReferenceType(), tx.getReferenceId(),
                tx.getAppointment() == null ? null : tx.getAppointment().getId(),
                tx.getPayment() == null ? null : tx.getPayment().getId(), tx.getCreatedAt(), "SIMULATED");
    }

    private static FinancialLedgerEntryResponse platformEntry(PlatformFinancialTransaction tx) {
        return new FinancialLedgerEntryResponse(tx.getId(), tx.getTransactionType().name(), tx.getAmount(),
                tx.getBalanceAfter(), tx.getReferenceType(), tx.getReferenceId(),
                tx.getAppointment() == null ? null : tx.getAppointment().getId(),
                tx.getPayment() == null ? null : tx.getPayment().getId(), tx.getCreatedAt(), "SIMULATED");
    }
}
