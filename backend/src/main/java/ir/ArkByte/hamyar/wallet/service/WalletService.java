package ir.ArkByte.hamyar.wallet.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;

import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.wallet.api.dto.WalletResponse;
import ir.ArkByte.hamyar.wallet.api.dto.WalletTransactionResponse;
import ir.ArkByte.hamyar.wallet.domain.Wallet;
import ir.ArkByte.hamyar.wallet.domain.WalletTransaction;
import ir.ArkByte.hamyar.wallet.domain.WalletTransactionType;
import ir.ArkByte.hamyar.wallet.mapper.WalletMapper;
import ir.ArkByte.hamyar.wallet.repository.WalletRepository;
import ir.ArkByte.hamyar.wallet.repository.WalletTransactionRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** Owns wallet balances and their immutable ledger. All amounts are Toman (IRT). */
@Service
@Transactional(readOnly = true)
public class WalletService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository transactionRepository;
    private final WalletMapper walletMapper;

    public WalletService(WalletRepository walletRepository,
                         WalletTransactionRepository transactionRepository,
                         WalletMapper walletMapper) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.walletMapper = walletMapper;
    }

    /** Creates a zero-balance wallet on first access, serialized on the user row. */
    @Transactional
    public WalletResponse getWalletForCurrentUser(Long userId) {
        return walletMapper.toResponse(getOrCreateLocked(userId));
    }

    @Transactional
    public BigDecimal getBalance(Long userId) {
        return getOrCreateLocked(userId).getBalance();
    }

    @Transactional
    public PageResponse<WalletTransactionResponse> getTransactions(Long userId, Pageable pageable) {
        Wallet wallet = getOrCreateLocked(userId);
        return PageMapper.toPageResponse(transactionRepository.findByWalletId(wallet.getId(), pageable),
                walletMapper::toResponse);
    }

    /** Internal credit operation; no REST endpoint exposes arbitrary wallet credits. */
    @Transactional
    public WalletTransactionResponse credit(Long userId, BigDecimal amount, String referenceType,
                                            Long referenceId, String description) {
        return apply(userId, amount, referenceType, referenceId, description,
                WalletTransactionType.CREDIT);
    }

    /** Internal debit operation with a locked balance check. */
    @Transactional
    public WalletTransactionResponse debit(Long userId, BigDecimal amount, String referenceType,
                                           Long referenceId, String description) {
        return apply(userId, amount, referenceType, referenceId, description,
                WalletTransactionType.DEBIT);
    }

    /** Locks the wallet without changing it so callers can follow wallet-before-ledger lock order. */
    @Transactional
    public void lockWalletForUpdate(Long userId) {
        getOrCreateLocked(userId);
    }

    private WalletTransactionResponse apply(Long userId, BigDecimal rawAmount, String referenceType,
                                            Long referenceId, String description,
                                            WalletTransactionType type) {
        BigDecimal amount = requirePositiveToman(rawAmount);
        if (!StringUtils.hasText(referenceType) || referenceType.length() > 40 || referenceId == null) {
            throw new BusinessRuleViolationException("شناسه مرجع تراکنش کیف پول معتبر نیست");
        }

        Wallet wallet = getOrCreateLocked(userId);
        var duplicate = transactionRepository.findByReferenceTypeAndReferenceIdAndType(
                referenceType, referenceId, type);
        if (duplicate.isPresent()) {
            WalletTransaction existing = duplicate.get();
            if (!Objects.equals(existing.getWallet().getId(), wallet.getId())
                    || existing.getAmount().compareTo(amount) != 0) {
                throw ConflictException.invalidState("مرجع تراکنش قبلاً با اطلاعات دیگری ثبت شده است");
            }
            return walletMapper.toResponse(existing);
        }

        BigDecimal balanceAfter;
        if (type == WalletTransactionType.CREDIT) {
            balanceAfter = wallet.getBalance().add(amount).setScale(2, RoundingMode.UNNECESSARY);
        } else {
            if (wallet.getBalance().compareTo(amount) < 0) {
                throw new BusinessRuleViolationException("موجودی کیف پول برای این برداشت کافی نیست");
            }
            balanceAfter = wallet.getBalance().subtract(amount).setScale(2, RoundingMode.UNNECESSARY);
        }
        if (balanceAfter.precision() > 19) {
            throw new BusinessRuleViolationException("مبلغ از سقف مجاز کیف پول بیشتر است");
        }
        if (balanceAfter.compareTo(ZERO) < 0) {
            throw new BusinessRuleViolationException("موجودی کیف پول نمی‌تواند منفی باشد");
        }

        wallet.applyBalance(balanceAfter);
        walletRepository.save(wallet);
        WalletTransaction entry = transactionRepository.save(new WalletTransaction(wallet, type, amount,
                balanceAfter, referenceType, referenceId, description));
        return walletMapper.toResponse(entry);
    }

    /**
     * Locks an existing wallet row. If none exists, a lock on the owning user serializes the
     * find-or-create sequence so parallel first-time requests cannot insert duplicate wallets.
     */
    private Wallet getOrCreateLocked(Long userId) {
        if (userId == null) {
            throw new ResourceNotFoundException("کاربر یافت نشد");
        }
        var existing = walletRepository.findByUserIdForUpdate(userId);
        if (existing.isPresent()) {
            return existing.get();
        }
        User user = walletRepository.lockUserForWalletCreation(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        existing = walletRepository.findByUserIdForUpdate(userId);
        if (existing.isPresent()) {
            return existing.get();
        }
        Wallet wallet = walletRepository.saveAndFlush(new Wallet(user));
        return wallet;
    }

    private static BigDecimal requirePositiveToman(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleViolationException("مبلغ باید بیشتر از صفر تومان باشد");
        }
        try {
            BigDecimal normalized = amount.setScale(2, RoundingMode.UNNECESSARY);
            if (normalized.precision() > 19) {
                throw new BusinessRuleViolationException("مبلغ از سقف مجاز کیف پول بیشتر است");
            }
            return normalized;
        } catch (ArithmeticException exception) {
            throw new BusinessRuleViolationException("مبلغ باید حداکثر دو رقم اعشار داشته باشد");
        }
    }
}
