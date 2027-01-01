package ir.ArkByte.hamyar.wallet.service;

import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.wallet.api.dto.DoctorWalletResponse;
import ir.ArkByte.hamyar.wallet.api.dto.DoctorWalletTransactionResponse;
import ir.ArkByte.hamyar.wallet.mapper.DoctorWalletMapper;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only view of the authenticated doctor's dedicated wallet.
 *
 * <p>The doctor wallet is the existing {@code doctor_financial_accounts} row and its immutable
 * {@code doctor_financial_transactions} ledger. Balance changes are still made only by the
 * existing allocation, cancellation, and withdrawal services while they hold the doctor/account
 * locks and the ledger's unique reference constraint. This service only provisions a missing
 * zero-balance wallet row on first access and projects the stored balance and entries.</p>
 */
@Service
@Transactional(readOnly = true)
public class DoctorWalletService {

    private final UserRepository users;
    private final DoctorRepository doctors;
    private final DoctorFinancialAccountRepository accounts;
    private final DoctorFinancialTransactionRepository transactions;
    private final DoctorWalletMapper mapper;

    public DoctorWalletService(UserRepository users, DoctorRepository doctors,
                               DoctorFinancialAccountRepository accounts,
                               DoctorFinancialTransactionRepository transactions,
                               DoctorWalletMapper mapper) {
        this.users = users;
        this.doctors = doctors;
        this.accounts = accounts;
        this.transactions = transactions;
        this.mapper = mapper;
    }

    /** Returns the caller's own wallet, creating a zero-balance account on first access. */
    @Transactional
    public DoctorWalletResponse getWallet(Long userId) {
        return mapper.toWallet(getOrCreateLocked(userId));
    }

    /** Returns only the caller's own wallet history, newest first by default. */
    @Transactional
    public PageResponse<DoctorWalletTransactionResponse> getTransactions(Long userId, Pageable pageable) {
        getOrCreateLocked(userId);
        return PageMapper.toPageResponse(
                transactions.findByAccountDoctorUserId(userId, pageable),
                mapper::toTransaction);
    }

    /**
     * Locks the owning doctor row before finding or creating the account, matching the lock order
     * used by appointment allocation, cancellation, and withdrawal services.
     */
    private DoctorFinancialAccount getOrCreateLocked(Long userId) {
        requireDoctor(userId);
        Doctor reference = doctors.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("پروفایل پزشک یافت نشد"));
        Doctor doctor = doctors.findByIdForUpdate(reference.getId())
                .orElseThrow(() -> new ResourceNotFoundException("پروفایل پزشک یافت نشد"));
        return accounts.findByDoctorIdForUpdate(doctor.getId())
                .orElseGet(() -> accounts.saveAndFlush(new DoctorFinancialAccount(doctor)));
    }

    private void requireDoctor(Long userId) {
        var user = users.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        if (user.getRole() == null || user.getRole().getName() != RoleName.DOCTOR) {
            throw new ForbiddenOperationException("دسترسی به کیف پول پزشک فقط برای پزشک مجاز است");
        }
    }
}
