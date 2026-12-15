package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.Doctor;

import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.payment.api.dto.DoctorWithdrawalRequest;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.DoctorWithdrawal;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorWithdrawalRepository;
import ir.ArkByte.hamyar.payment.service.DoctorWithdrawalRequestFingerprinter;
import ir.ArkByte.hamyar.payment.service.DoctorWithdrawalService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DoctorWithdrawalServiceTest {

    private final DoctorRepository doctors = org.mockito.Mockito.mock(DoctorRepository.class);
    private final DoctorFinancialAccountRepository accounts =
            org.mockito.Mockito.mock(DoctorFinancialAccountRepository.class);
    private final DoctorFinancialTransactionRepository transactions =
            org.mockito.Mockito.mock(DoctorFinancialTransactionRepository.class);
    private final DoctorWithdrawalRepository withdrawals =
            org.mockito.Mockito.mock(DoctorWithdrawalRepository.class);
    private final DoctorWithdrawalRequestFingerprinter fingerprinter =
            new DoctorWithdrawalRequestFingerprinter("unit-test-withdrawal-fingerprint-secret-32-bytes");
    private final DoctorWithdrawalService service = new DoctorWithdrawalService(
            doctors, accounts, transactions, withdrawals, fingerprinter);

    private Doctor doctor;
    private DoctorFinancialAccount account;

    @BeforeEach
    void setUp() {
        User user = TestFixtures.user(22L, RoleName.DOCTOR);
        doctor = TestFixtures.doctor(42L, user, TestFixtures.specialty(2, "General"));
        account = new DoctorFinancialAccount(doctor);
        account.applyBalances(new BigDecimal("100.00"), new BigDecimal("30.00"));
        when(doctors.findByUserId(22L)).thenReturn(Optional.of(doctor));
        when(doctors.findByIdForUpdate(42L)).thenReturn(Optional.of(doctor));
        when(accounts.findByDoctorIdForUpdate(42L)).thenReturn(Optional.of(account));
        when(withdrawals.findByDoctorIdAndIdempotencyKey(42L, "request-1"))
                .thenReturn(Optional.empty());
        when(withdrawals.saveAndFlush(any(DoctorWithdrawal.class))).thenAnswer(invocation -> {
            DoctorWithdrawal withdrawal = invocation.getArgument(0);
            TestFixtures.setField(withdrawal, "id", 501L);
            return withdrawal;
        });
    }

    @Test
    void withdrawsOnlyTheNetAvailableBalanceAndWritesMatchingLedgerSnapshot() {
        var response = service.create(22L, "request-1", new DoctorWithdrawalRequest(
                new BigDecimal("70.00"), validCard(), validIban()));

        assertEquals(501L, response.id());
        assertEquals(new BigDecimal("30.00"), response.availableBalanceAfter());
        assertEquals(new BigDecimal("30.00"), response.outstandingDebtAfter());
        assertEquals("************" + validCard().substring(12), response.maskedCardNumber());
        assertEquals("IR" + "*".repeat(20) + validIban().substring(22), response.maskedIban());
        assertEquals(new BigDecimal("30.00"), account.getAvailableBalance());
        assertEquals(new BigDecimal("30.00"), account.getOutstandingDebt());
        verify(accounts).save(account);

        ArgumentCaptor<DoctorFinancialTransaction> transactionCaptor =
                ArgumentCaptor.forClass(DoctorFinancialTransaction.class);
        verify(transactions).saveAndFlush(transactionCaptor.capture());
        DoctorFinancialTransaction entry = transactionCaptor.getValue();
        assertEquals(DoctorFinancialTransaction.Type.WITHDRAWAL, entry.getTransactionType());
        assertEquals(new BigDecimal("70.00"), entry.getAmount());
        assertEquals(new BigDecimal("30.00"), entry.getAvailableBalanceAfter());
        assertEquals(new BigDecimal("30.00"), entry.getOutstandingDebtAfter());
        assertEquals("WITHDRAWAL", entry.getReferenceType());
        assertEquals(501L, entry.getReferenceId());
        assertEquals(501L, entry.getWithdrawal().getId());
    }

    @Test
    void rejectsWithdrawalThatWouldConsumeFundsReservedByOutstandingDebt() {
        assertThrows(BusinessRuleViolationException.class, () -> service.create(22L, "request-1",
                new DoctorWithdrawalRequest(new BigDecimal("71.00"), validCard(), validIban())));

        verify(accounts, never()).save(any());
        verify(withdrawals, never()).saveAndFlush(any());
        verify(transactions, never()).saveAndFlush(any());
    }

    @Test
    void rejectsInvalidCardOrIbanWithoutIncludingSensitiveInputInError() {
        String card = "6123456789012345";
        BusinessRuleViolationException cardFailure = assertThrows(BusinessRuleViolationException.class,
                () -> service.create(22L, "request-1",
                        new DoctorWithdrawalRequest(new BigDecimal("10.00"), card, validIban())));
        org.junit.jupiter.api.Assertions.assertFalse(cardFailure.getMessage().contains(card));

        BusinessRuleViolationException ibanFailure = assertThrows(BusinessRuleViolationException.class,
                () -> service.create(22L, "request-1",
                        new DoctorWithdrawalRequest(new BigDecimal("10.00"), validCard(),
                                "IR000000000000000000000000")));
        org.junit.jupiter.api.Assertions.assertFalse(ibanFailure.getMessage().contains("IR000000000000000000000000"));
    }

    @Test
    void rejectsNonpositiveAndExcessPrecisionAmounts() {
        assertThrows(BusinessRuleViolationException.class, () -> service.create(22L, "request-1",
                new DoctorWithdrawalRequest(BigDecimal.ZERO, validCard(), validIban())));
        assertThrows(BusinessRuleViolationException.class, () -> service.create(22L, "request-1",
                new DoctorWithdrawalRequest(new BigDecimal("1.001"), validCard(), validIban())));
        verify(accounts, never()).save(any());
    }

    @Test
    void individualWithdrawalLookupIsScopedToTheAuthenticatedDoctor() {
        when(withdrawals.findByIdAndDoctorUserId(900L, 22L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.get(22L, 900L));
        verify(withdrawals).findByIdAndDoctorUserId(900L, 22L);
    }

    @Test
    void duplicateIdempotencyKeyReturnsOriginalWithdrawalWithoutAnotherDebit() {
        DoctorWithdrawal existing = new DoctorWithdrawal(doctor, account, new BigDecimal("70.00"),
                new BigDecimal("100.00"), new BigDecimal("30.00"), new BigDecimal("30.00"),
                new BigDecimal("30.00"), "************" + validCard().substring(12),
                "IR" + "*".repeat(20) + validIban().substring(22),
                "request-1", fingerprinter.fingerprint(new BigDecimal("70.00"), validCard(), validIban()),
                java.time.Instant.parse("2026-01-01T00:00:00Z"));
        TestFixtures.setField(existing, "id", 900L);
        when(withdrawals.findByDoctorIdAndIdempotencyKey(42L, "request-1"))
                .thenReturn(Optional.of(existing));

        var response = service.create(22L, "request-1", new DoctorWithdrawalRequest(
                new BigDecimal("70.00"), validCard(), validIban()));

        assertEquals(900L, response.id());
        verify(accounts, never()).save(any());
        verify(withdrawals, never()).saveAndFlush(any());
        verify(transactions, never()).saveAndFlush(any());
    }

    @Test
    void sameIdempotencyKeyWithDifferentAmountIsRejected() {
        DoctorWithdrawal existing = existingWithdrawal(
                fingerprinter.fingerprint(new BigDecimal("70.00"), validCard(), validIban()));
        when(withdrawals.findByDoctorIdAndIdempotencyKey(42L, "request-1"))
                .thenReturn(Optional.of(existing));

        assertThrows(ConflictException.class, () -> service.create(22L, "request-1",
                new DoctorWithdrawalRequest(new BigDecimal("60.00"), validCard(), validIban())));
        verify(accounts, never()).save(any());
        verify(transactions, never()).saveAndFlush(any());
    }

    @Test
    void sameIdempotencyKeyWithDifferentBankDetailsIsRejected() {
        DoctorWithdrawal existing = existingWithdrawal(
                fingerprinter.fingerprint(new BigDecimal("70.00"), validCard(), validIban()));
        when(withdrawals.findByDoctorIdAndIdempotencyKey(42L, "request-1"))
                .thenReturn(Optional.of(existing));

        assertThrows(ConflictException.class, () -> service.create(22L, "request-1",
                new DoctorWithdrawalRequest(new BigDecimal("70.00"), differentValidCard(), validIban())));
        assertThrows(ConflictException.class, () -> service.create(22L, "request-1",
                new DoctorWithdrawalRequest(new BigDecimal("70.00"), validCard(), differentValidIban())));
        verify(accounts, never()).save(any());
        verify(transactions, never()).saveAndFlush(any());
    }

    private DoctorWithdrawal existingWithdrawal(String fingerprint) {
        DoctorWithdrawal existing = new DoctorWithdrawal(doctor, account, new BigDecimal("70.00"),
                new BigDecimal("100.00"), new BigDecimal("30.00"), new BigDecimal("30.00"),
                new BigDecimal("30.00"), "************" + validCard().substring(12),
                "IR" + "*".repeat(20) + validIban().substring(22), "request-1", fingerprint,
                java.time.Instant.parse("2026-01-01T00:00:00Z"));
        TestFixtures.setField(existing, "id", 900L);
        return existing;
    }

    private static String validCard() {
        String prefix = "603799123456789";
        for (int digit = 0; digit <= 9; digit++) {
            String candidate = prefix + digit;
            if (passesLuhn(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to construct test card");
    }

    private static boolean passesLuhn(String digits) {
        int sum = 0;
        boolean doubleDigit = false;
        for (int index = digits.length() - 1; index >= 0; index--) {
            int value = digits.charAt(index) - '0';
            if (doubleDigit) {
                value *= 2;
                if (value > 9) {
                    value -= 9;
                }
            }
            sum += value;
            doubleDigit = !doubleDigit;
        }
        return sum % 10 == 0;
    }

    private static String differentValidCard() {
        String prefix = "603799987654321";
        for (int digit = 0; digit <= 9; digit++) {
            String candidate = prefix + digit;
            if (passesLuhn(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to construct test card");
    }

    private static String validIban() {
        return ibanForBody("1234567890123456789012");
    }

    private static String differentValidIban() {
        return ibanForBody("2234567890123456789012");
    }

    private static String ibanForBody(String body) {
        String rearranged = body + "182700";
        int remainder = 0;
        for (int index = 0; index < rearranged.length(); index++) {
            remainder = (remainder * 10 + rearranged.charAt(index) - '0') % 97;
        }
        int checkDigits = 98 - remainder;
        return "IR" + String.format("%02d", checkDigits) + body;
    }
}
