package ir.ArkByte.hamyar.payment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.payment.api.dto.DoctorWithdrawalRequest;
import ir.ArkByte.hamyar.payment.api.dto.DoctorWithdrawalResponse;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.DoctorWithdrawal;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorWithdrawalRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DoctorWithdrawalService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private final DoctorRepository doctors;
    private final DoctorFinancialAccountRepository accounts;
    private final DoctorFinancialTransactionRepository transactions;
    private final DoctorWithdrawalRepository withdrawals;
    private final DoctorWithdrawalRequestFingerprinter requestFingerprinter;

    public DoctorWithdrawalService(DoctorRepository doctors,
                                   DoctorFinancialAccountRepository accounts,
                                   DoctorFinancialTransactionRepository transactions,
                                   DoctorWithdrawalRepository withdrawals,
                                   DoctorWithdrawalRequestFingerprinter requestFingerprinter) {
        this.doctors = doctors;
        this.accounts = accounts;
        this.transactions = transactions;
        this.withdrawals = withdrawals;
        this.requestFingerprinter = requestFingerprinter;
    }

    @Transactional
    public DoctorWithdrawalResponse create(Long userId, String idempotencyKey,
                                           DoctorWithdrawalRequest request) {
        String key = normalizeIdempotencyKey(idempotencyKey);
        if (request == null) {
            throw new BusinessRuleViolationException("درخواست برداشت الزامی است");
        }
        BigDecimal amount = normalizeAmount(request.amount());
        DoctorWithdrawalBankDetails.MaskedDetails bankDetails =
                DoctorWithdrawalBankDetails.validateAndMask(request.cardNumber(), request.iban());
        String requestFingerprint = requestFingerprinter.fingerprint(
                amount, request.cardNumber(), request.iban());

        Doctor doctorReference = doctors.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("پروفایل پزشک یافت نشد"));
        Doctor doctor = doctors.findByIdForUpdate(doctorReference.getId())
                .orElseThrow(() -> new ResourceNotFoundException("پروفایل پزشک یافت نشد"));
        DoctorFinancialAccount account = accounts.findByDoctorIdForUpdate(doctor.getId())
                .orElseGet(() -> accounts.saveAndFlush(new DoctorFinancialAccount(doctor)));

        var existing = withdrawals.findByDoctorIdAndIdempotencyKey(doctor.getId(), key);
        if (existing.isPresent()) {
            String previousFingerprint = existing.get().getRequestFingerprint();
            if (previousFingerprint == null || !MessageDigest.isEqual(
                    previousFingerprint.getBytes(StandardCharsets.US_ASCII),
                    requestFingerprint.getBytes(StandardCharsets.US_ASCII))) {
                throw ConflictException.invalidState(
                        "این کلید درخواست قبلاً برای یک درخواست برداشت دیگر استفاده شده است");
            }
            return DoctorWithdrawalResponse.from(existing.get());
        }

        BigDecimal availableBefore = account.getAvailableBalance();
        BigDecimal debtBefore = account.getOutstandingDebt();
        BigDecimal withdrawable = availableBefore.subtract(debtBefore).max(ZERO);
        if (amount.compareTo(withdrawable) > 0) {
            throw new BusinessRuleViolationException("موجودی قابل برداشت برای این درخواست کافی نیست");
        }

        BigDecimal availableAfter = availableBefore.subtract(amount).setScale(2, RoundingMode.UNNECESSARY);
        account.applyBalances(availableAfter, debtBefore);
        accounts.save(account);

        Instant completedAt = Instant.now();
        DoctorWithdrawal withdrawal = withdrawals.saveAndFlush(new DoctorWithdrawal(doctor, account,
                amount, availableBefore, availableAfter, debtBefore, debtBefore,
                bankDetails.cardNumber(), bankDetails.iban(), key, requestFingerprint, completedAt));
        transactions.saveAndFlush(new DoctorFinancialTransaction(account, withdrawal,
                DoctorFinancialTransaction.Type.WITHDRAWAL, amount, availableAfter, debtBefore,
                "WITHDRAWAL", withdrawal.getId()));

        return DoctorWithdrawalResponse.from(withdrawal);
    }

    @Transactional(readOnly = true)
    public PageResponse<DoctorWithdrawalResponse> history(Long userId, Pageable pageable) {
        if (doctors.findByUserId(userId).isEmpty()) {
            throw new ResourceNotFoundException("پروفایل پزشک یافت نشد");
        }
        return PageMapper.toPageResponse(withdrawals.findByDoctorUserId(userId, pageable),
                DoctorWithdrawalResponse::from);
    }

    @Transactional(readOnly = true)
    public DoctorWithdrawalResponse get(Long userId, Long withdrawalId) {
        if (doctors.findByUserId(userId).isEmpty()) {
            throw new ResourceNotFoundException("پروفایل پزشک یافت نشد");
        }
        return withdrawals.findByIdAndDoctorUserId(withdrawalId, userId)
                .map(DoctorWithdrawalResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("درخواست برداشت یافت نشد"));
    }

    private static String normalizeIdempotencyKey(String key) {
        String normalized = key == null ? "" : key.trim();
        if (normalized.isEmpty() || normalized.length() > 80) {
            throw new BusinessRuleViolationException("کلید یکتای درخواست باید بین 1 تا 80 نویسه باشد");
        }
        return normalized;
    }

    private static BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0
                || amount.stripTrailingZeros().scale() > 2
                || amount.precision() - amount.scale() > 17) {
            throw new BusinessRuleViolationException("مبلغ برداشت باید مثبت و حداکثر با دو رقم اعشار باشد");
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }
}
