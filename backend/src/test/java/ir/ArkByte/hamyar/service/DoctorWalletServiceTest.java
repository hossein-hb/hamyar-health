package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.wallet.mapper.DoctorWalletMapper;
import ir.ArkByte.hamyar.wallet.service.DoctorWalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class DoctorWalletServiceTest {

    private static final long USER_ID = 22L;
    private static final long DOCTOR_ID = 42L;
    private static final long ACCOUNT_ID = 18L;

    @Mock private UserRepository users;
    @Mock private DoctorRepository doctors;
    @Mock private DoctorFinancialAccountRepository accounts;
    @Mock private DoctorFinancialTransactionRepository transactions;

    private DoctorWalletService service;
    private User doctorUser;
    private Doctor doctor;
    private DoctorFinancialAccount account;

    @BeforeEach
    void setUp() {
        service = new DoctorWalletService(users, doctors, accounts, transactions,
                new DoctorWalletMapper());
        doctorUser = TestFixtures.user(USER_ID, RoleName.DOCTOR);
        doctor = TestFixtures.doctor(DOCTOR_ID, doctorUser, TestFixtures.specialty(2, "General"));
        account = new DoctorFinancialAccount(doctor);
        TestFixtures.setField(account, "id", ACCOUNT_ID);
    }

    @Test
    @DisplayName("first wallet access creates one zero-balance wallet under the doctor and account locks")
    void firstAccessCreatesZeroBalanceWallet() {
        when(users.findById(USER_ID)).thenReturn(Optional.of(doctorUser));
        when(doctors.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(doctors.findByIdForUpdate(DOCTOR_ID)).thenReturn(Optional.of(doctor));
        when(accounts.findByDoctorIdForUpdate(DOCTOR_ID)).thenReturn(Optional.empty());
        when(accounts.saveAndFlush(any(DoctorFinancialAccount.class))).thenAnswer(invocation -> {
            DoctorFinancialAccount created = invocation.getArgument(0);
            TestFixtures.setField(created, "id", ACCOUNT_ID);
            return created;
        });

        var response = service.getWallet(USER_ID);

        assertEquals(ACCOUNT_ID, response.id());
        assertEquals(DOCTOR_ID, response.doctorId());
        assertEquals(0, response.balance().compareTo(new BigDecimal("0.00")));
        assertEquals(0, response.outstandingDebt().compareTo(new BigDecimal("0.00")));
        assertEquals("IRT", response.currency());
        assertEquals("SIMULATED", response.executionMode());
        verify(doctors).findByIdForUpdate(DOCTOR_ID);
        verify(accounts).findByDoctorIdForUpdate(DOCTOR_ID);
        verify(accounts).saveAndFlush(any(DoctorFinancialAccount.class));
    }

    @Test
    @DisplayName("existing wallet returns the stored balance and debt without creating another account")
    void existingWalletIsReturnedWithoutRecreation() {
        account.applyBalances(new BigDecimal("120.00"), new BigDecimal("30.00"));
        when(users.findById(USER_ID)).thenReturn(Optional.of(doctorUser));
        when(doctors.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(doctors.findByIdForUpdate(DOCTOR_ID)).thenReturn(Optional.of(doctor));
        when(accounts.findByDoctorIdForUpdate(DOCTOR_ID)).thenReturn(Optional.of(account));

        var response = service.getWallet(USER_ID);

        assertEquals(0, response.balance().compareTo(new BigDecimal("120.00")));
        assertEquals(0, response.outstandingDebt().compareTo(new BigDecimal("30.00")));
        verify(accounts, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("transaction history uses only the authenticated doctor's account and maps posted entries")
    void transactionHistoryIsScopedToOwnWallet() {
        account.applyBalances(new BigDecimal("100.00"), BigDecimal.ZERO);
        DoctorFinancialTransaction entry = new DoctorFinancialTransaction(account, null, null,
                DoctorFinancialTransaction.Type.APPOINTMENT_EARNING, new BigDecimal("100.00"),
                new BigDecimal("100.00"), BigDecimal.ZERO, "PAYMENT", 51L);
        TestFixtures.setField(entry, "id", 201L);
        TestFixtures.setField(entry, "createdAt", Instant.parse("2026-12-15T10:00:00Z"));
        Pageable pageable = PageRequest.of(0, 20);
        when(users.findById(USER_ID)).thenReturn(Optional.of(doctorUser));
        when(doctors.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(doctors.findByIdForUpdate(DOCTOR_ID)).thenReturn(Optional.of(doctor));
        when(accounts.findByDoctorIdForUpdate(DOCTOR_ID)).thenReturn(Optional.of(account));
        when(transactions.findByAccountDoctorUserId(USER_ID, pageable))
                .thenReturn(new PageImpl<>(List.of(entry), pageable, 1));

        var page = service.getTransactions(USER_ID, pageable);

        assertEquals(1, page.content().size());
        assertEquals(1, page.totalElements());
        var response = page.content().get(0);
        assertEquals(201L, response.id());
        assertEquals("APPOINTMENT_EARNING", response.transactionType());
        assertEquals("CREDIT", response.direction());
        assertEquals("COMPLETED", response.status());
        assertEquals(0, response.amount().compareTo(new BigDecimal("100.00")));
        assertEquals(0, response.balanceAfter().compareTo(new BigDecimal("100.00")));
        assertEquals(0, response.outstandingDebtAfter().compareTo(BigDecimal.ZERO));
        assertEquals("PAYMENT", response.referenceType());
        assertEquals(51L, response.referenceId());
        assertEquals("SIMULATED", response.executionMode());
        verify(transactions).findByAccountDoctorUserId(USER_ID, pageable);
    }

    @Test
    @DisplayName("transaction history creates the wallet on first access and never accepts another doctor id")
    void firstHistoryAccessCreatesWalletAndUsesAuthenticatedUserIdOnly() {
        when(users.findById(USER_ID)).thenReturn(Optional.of(doctorUser));
        when(doctors.findByUserId(USER_ID)).thenReturn(Optional.of(doctor));
        when(doctors.findByIdForUpdate(DOCTOR_ID)).thenReturn(Optional.of(doctor));
        when(accounts.findByDoctorIdForUpdate(DOCTOR_ID)).thenReturn(Optional.empty());
        when(accounts.saveAndFlush(any(DoctorFinancialAccount.class))).thenAnswer(invocation -> {
            DoctorFinancialAccount created = invocation.getArgument(0);
            TestFixtures.setField(created, "id", ACCOUNT_ID);
            return created;
        });
        Pageable pageable = PageRequest.of(0, 20);
        when(transactions.findByAccountDoctorUserId(USER_ID, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        var page = service.getTransactions(USER_ID, pageable);

        assertEquals(0, page.totalElements());
        verify(transactions).findByAccountDoctorUserId(USER_ID, pageable);
        verify(accounts).saveAndFlush(any(DoctorFinancialAccount.class));
    }

    @Test
    @DisplayName("non-doctor callers are rejected before any wallet lookup or creation")
    void nonDoctorIsForbidden() {
        User patient = TestFixtures.user(USER_ID, RoleName.PATIENT);
        when(users.findById(USER_ID)).thenReturn(Optional.of(patient));

        assertThrows(ForbiddenOperationException.class, () -> service.getWallet(USER_ID));
        verify(doctors, never()).findByUserId(any());
        verify(accounts, never()).findByDoctorIdForUpdate(any());
        verify(accounts, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("a doctor role without a doctor profile is reported as not found")
    void missingDoctorProfileIsNotFound() {
        when(users.findById(USER_ID)).thenReturn(Optional.of(doctorUser));
        when(doctors.findByUserId(USER_ID)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.getWallet(USER_ID));
        verify(accounts, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("transaction type directions distinguish wallet credits, debits, and debt-only entries")
    void transactionDirectionsMatchExistingLedgerSemantics() {
        var mapper = new DoctorWalletMapper();
        assertEquals("DEBIT", mapper.toTransaction(transaction(
                DoctorFinancialTransaction.Type.WITHDRAWAL)).direction());
        assertEquals("DEBIT", mapper.toTransaction(transaction(
                DoctorFinancialTransaction.Type.CANCELLATION_PENALTY)).direction());
        assertEquals("CREDIT", mapper.toTransaction(transaction(
                DoctorFinancialTransaction.Type.CANCELLATION_COMPENSATION)).direction());
        assertEquals("DEBT_INCREASE", mapper.toTransaction(transaction(
                DoctorFinancialTransaction.Type.DEBT_CREATED)).direction());
        assertEquals("DEBT_DECREASE", mapper.toTransaction(transaction(
                DoctorFinancialTransaction.Type.DEBT_REPAID)).direction());
    }

    private DoctorFinancialTransaction transaction(DoctorFinancialTransaction.Type type) {
        return new DoctorFinancialTransaction(account, null, null, type, new BigDecimal("10.00"),
                new BigDecimal("90.00"), new BigDecimal("10.00"), "TEST", 1L);
    }
}
