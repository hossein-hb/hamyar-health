package ir.ArkByte.hamyar.payment.service;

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
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialTransaction;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialTransactionRepository;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class FinancialQueryService {

    private static final short PLATFORM_ACCOUNT_ID = 1;

    private final UserRepository users;
    private final DoctorRepository doctors;
    private final DoctorFinancialAccountRepository doctorAccounts;
    private final DoctorFinancialTransactionRepository doctorTransactions;
    private final PlatformFinancialAccountRepository platformAccounts;
    private final PlatformFinancialTransactionRepository platformTransactions;

    public FinancialQueryService(UserRepository users, DoctorRepository doctors,
                                 DoctorFinancialAccountRepository doctorAccounts,
                                 DoctorFinancialTransactionRepository doctorTransactions,
                                 PlatformFinancialAccountRepository platformAccounts,
                                 PlatformFinancialTransactionRepository platformTransactions) {
        this.users = users;
        this.doctors = doctors;
        this.doctorAccounts = doctorAccounts;
        this.doctorTransactions = doctorTransactions;
        this.platformAccounts = platformAccounts;
        this.platformTransactions = platformTransactions;
    }

    public DoctorFinancialSummaryResponse doctorSummary(Long userId) {
        requireRole(userId, RoleName.DOCTOR);
        var doctor = doctors.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("پروفایل پزشک یافت نشد"));
        DoctorFinancialAccount account = doctorAccounts.findByDoctorId(doctor.getId()).orElse(null);
        return account == null
                ? new DoctorFinancialSummaryResponse(doctor.getId(), java.math.BigDecimal.ZERO,
                        java.math.BigDecimal.ZERO, "IRT", "SIMULATED")
                : new DoctorFinancialSummaryResponse(doctor.getId(), account.getAvailableBalance(),
                        account.getOutstandingDebt(), "IRT", "SIMULATED");
    }

    public PageResponse<FinancialLedgerEntryResponse> doctorLedger(Long userId, Pageable pageable) {
        requireRole(userId, RoleName.DOCTOR);
        return PageMapper.toPageResponse(doctorTransactions.findByAccountDoctorUserId(userId, pageable),
                FinancialQueryService::doctorEntry);
    }

    public PlatformFinancialSummaryResponse platformSummary(Long userId) {
        requireRole(userId, RoleName.ADMIN);
        PlatformFinancialAccount account = platformAccounts.findById(PLATFORM_ACCOUNT_ID)
                .orElseThrow(() -> new IllegalStateException("Hamyar platform financial account is not initialized"));
        return new PlatformFinancialSummaryResponse(account.getBalance(), "IRT", "SIMULATED");
    }

    public PageResponse<FinancialLedgerEntryResponse> platformLedger(Long userId, Pageable pageable) {
        requireRole(userId, RoleName.ADMIN);
        return PageMapper.toPageResponse(platformTransactions.findAllByOrderByCreatedAtDesc(pageable),
                FinancialQueryService::platformEntry);
    }

    private void requireRole(Long userId, RoleName expected) {
        var user = users.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        if (user.getRole() == null || user.getRole().getName() != expected) {
            throw new ForbiddenOperationException("دسترسی به اطلاعات مالی مجاز نیست");
        }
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
