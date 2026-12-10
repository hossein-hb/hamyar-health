package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.wallet.domain.Wallet;
import ir.ArkByte.hamyar.wallet.domain.WalletTransaction;
import ir.ArkByte.hamyar.wallet.domain.WalletTransactionType;
import ir.ArkByte.hamyar.wallet.mapper.WalletMapper;
import ir.ArkByte.hamyar.wallet.repository.WalletRepository;
import ir.ArkByte.hamyar.wallet.repository.WalletTransactionRepository;
import ir.ArkByte.hamyar.wallet.service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    private static final long USER_ID = 10L;

    @Mock private WalletRepository walletRepository;
    @Mock private WalletTransactionRepository transactionRepository;

    private WalletService walletService;
    private User user;
    private Wallet wallet;

    @BeforeEach
    void setUp() {
        walletService = new WalletService(walletRepository, transactionRepository, new WalletMapper());
        user = TestFixtures.user(USER_ID, RoleName.PATIENT);
        wallet = new Wallet(user);
        TestFixtures.setField(wallet, "id", 70L);
    }

    @Test
    @DisplayName("first wallet access creates one zero-balance wallet while holding the user lock")
    void firstAccessCreatesZeroBalanceWallet() {
        when(walletRepository.findByUserIdForUpdate(USER_ID))
                .thenReturn(Optional.empty(), Optional.empty());
        when(walletRepository.lockUserForWalletCreation(USER_ID)).thenReturn(Optional.of(user));
        when(walletRepository.saveAndFlush(any(Wallet.class))).thenAnswer(invocation -> {
            Wallet created = invocation.getArgument(0);
            TestFixtures.setField(created, "id", 70L);
            return created;
        });

        var response = walletService.getWalletForCurrentUser(USER_ID);

        assertEquals(0, response.balance().compareTo(new BigDecimal("0.00")));
        assertEquals("IRT", response.currency());
        verify(walletRepository).lockUserForWalletCreation(USER_ID);
        verify(walletRepository).saveAndFlush(any(Wallet.class));
    }

    @Test
    @DisplayName("credit records the exact balance after the ledger entry")
    void creditUpdatesBalanceAndWritesLedger() {
        when(walletRepository.findByUserIdForUpdate(USER_ID)).thenReturn(Optional.of(wallet));
        when(transactionRepository.findByReferenceTypeAndReferenceIdAndType(
                "PAYMENT", 900L, WalletTransactionType.CREDIT)).thenReturn(Optional.empty());
        when(transactionRepository.save(any(WalletTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = walletService.credit(USER_ID, new BigDecimal("50000.00"),
                "PAYMENT", 900L, "Top-up");

        assertEquals(0, wallet.getBalance().compareTo(new BigDecimal("50000.00")));
        assertEquals(0, response.balanceAfter().compareTo(new BigDecimal("50000.00")));
        assertEquals(WalletTransactionType.CREDIT, response.type());
        verify(walletRepository).findByUserIdForUpdate(USER_ID);
        verify(transactionRepository).save(any(WalletTransaction.class));
    }

    @Test
    @DisplayName("debit reduces the balance and records the resulting ledger balance")
    void debitUpdatesBalanceAndWritesLedger() {
        wallet.applyBalance(new BigDecimal("700.00"));
        when(walletRepository.findByUserIdForUpdate(USER_ID)).thenReturn(Optional.of(wallet));
        when(transactionRepository.findByReferenceTypeAndReferenceIdAndType(
                "ORDER", 906L, WalletTransactionType.DEBIT)).thenReturn(Optional.empty());
        when(transactionRepository.save(any(WalletTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = walletService.debit(USER_ID, new BigDecimal("200.00"),
                "ORDER", 906L, "Purchase");

        assertEquals(0, wallet.getBalance().compareTo(new BigDecimal("500.00")));
        assertEquals(0, response.balanceAfter().compareTo(new BigDecimal("500.00")));
        assertEquals(WalletTransactionType.DEBIT, response.type());
    }

    @Test
    @DisplayName("debit rejects an amount greater than the locked balance")
    void debitRejectsInsufficientFunds() {
        when(walletRepository.findByUserIdForUpdate(USER_ID)).thenReturn(Optional.of(wallet));

        assertThrows(BusinessRuleViolationException.class,
                () -> walletService.debit(USER_ID, new BigDecimal("1.00"),
                        "TEST", 901L, "Debit"));
    }

    @Test
    @DisplayName("amounts must be positive and exact to two decimals")
    void invalidAmountsAreRejected() {
        assertThrows(BusinessRuleViolationException.class,
                () -> walletService.credit(USER_ID, new BigDecimal("0.001"),
                        "TEST", 902L, "Invalid"));
        assertThrows(BusinessRuleViolationException.class,
                () -> walletService.credit(USER_ID, new BigDecimal("10.001"),
                        "TEST", 903L, "Invalid precision"));
    }

    @Test
    @DisplayName("repeating the same reference is idempotent and does not change the balance twice")
    void duplicateReferenceReturnsExistingEntry() {
        wallet.applyBalance(new BigDecimal("500.00"));
        WalletTransaction prior = new WalletTransaction(wallet, WalletTransactionType.CREDIT,
                new BigDecimal("500.00"), new BigDecimal("500.00"), "PAYMENT", 904L, "Top-up");
        when(walletRepository.findByUserIdForUpdate(USER_ID)).thenReturn(Optional.of(wallet));
        when(transactionRepository.findByReferenceTypeAndReferenceIdAndType(
                "PAYMENT", 904L, WalletTransactionType.CREDIT)).thenReturn(Optional.of(prior));

        var response = walletService.credit(USER_ID, new BigDecimal("500.00"),
                "PAYMENT", 904L, "Duplicate");

        assertEquals(0, wallet.getBalance().compareTo(new BigDecimal("500.00")));
        assertEquals(0, response.balanceAfter().compareTo(new BigDecimal("500.00")));
    }

    @Test
    @DisplayName("a reused reference with different amount is a conflict")
    void duplicateReferenceWithDifferentAmountConflicts() {
        WalletTransaction prior = new WalletTransaction(wallet, WalletTransactionType.CREDIT,
                new BigDecimal("500.00"), new BigDecimal("500.00"), "PAYMENT", 905L, "Top-up");
        when(walletRepository.findByUserIdForUpdate(USER_ID)).thenReturn(Optional.of(wallet));
        when(transactionRepository.findByReferenceTypeAndReferenceIdAndType(
                "PAYMENT", 905L, WalletTransactionType.CREDIT)).thenReturn(Optional.of(prior));

        assertThrows(ConflictException.class,
                () -> walletService.credit(USER_ID, new BigDecimal("600.00"),
                        "PAYMENT", 905L, "Changed"));
    }
}
