package ir.ArkByte.hamyar.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.payment.domain.AppointmentCancellation;
import ir.ArkByte.hamyar.payment.domain.CancellationActor;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentAllocation;
import ir.ArkByte.hamyar.payment.domain.PaymentAllocationType;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialTransaction;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentAllocationRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.service.CancellationFinancialLedgerService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class FinancialLedgerLockOrderTest {

    @Test
    void refundReversalLocksDoctorAccountBeforePlatformAccount() {
        var patient = TestFixtures.user(1L, RoleName.PATIENT);
        var doctor = TestFixtures.doctor(20L, TestFixtures.user(2L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "General"));
        var appointment = appointment(patient, doctor);
        var policy = new CommissionPolicy(1L, new BigDecimal("10.00"),
                TestFixtures.user(3L, RoleName.ADMIN));
        var payment = new Payment(patient, new BigDecimal("100.00"), "Appointment", "MOCK",
                appointment, doctor, policy, new BigDecimal("10.00"),
                new BigDecimal("90.00"), new BigDecimal("10.00"));
        TestFixtures.setField(payment, "id", 40L);
        var cancellation = new AppointmentCancellation(appointment, payment, CancellationActor.SYSTEM,
                null, null, null, null, BigDecimal.ZERO, null, BigDecimal.ZERO,
                new BigDecimal("30.00"), new BigDecimal("70.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("100.00"), "System cancellation", null, null, null);
        var doctorAllocation = new PaymentAllocation(payment, appointment, doctor, policy,
                PaymentAllocationType.DOCTOR_EARNING, new BigDecimal("90.00"), new BigDecimal("90.00"));
        var platformAllocation = new PaymentAllocation(payment, appointment, doctor, policy,
                PaymentAllocationType.HAMYAR_COMMISSION, new BigDecimal("10.00"), new BigDecimal("10.00"));

        DoctorRepository doctors = mock(DoctorRepository.class);
        DoctorFinancialAccountRepository doctorAccounts = mock(DoctorFinancialAccountRepository.class);
        DoctorFinancialTransactionRepository doctorTransactions = mock(DoctorFinancialTransactionRepository.class);
        PlatformFinancialAccountRepository platformAccounts = mock(PlatformFinancialAccountRepository.class);
        PlatformFinancialTransactionRepository platformTransactions = mock(PlatformFinancialTransactionRepository.class);
        PaymentAllocationRepository allocations = mock(PaymentAllocationRepository.class);
        DoctorFinancialAccount doctorAccount = mock(DoctorFinancialAccount.class);
        PlatformFinancialAccount platformAccount = mock(PlatformFinancialAccount.class);

        when(allocations.existsByPaymentId(40L)).thenReturn(true);
        when(allocations.findByPaymentId(40L)).thenReturn(List.of(doctorAllocation, platformAllocation));
        when(doctorTransactions.findByReferenceTypeAndReferenceIdAndTransactionType(
                anyString(), anyLong(), any())).thenReturn(Optional.empty());
        when(doctorTransactions.sumBySourceAllocationAndType(any(), any())).thenReturn(BigDecimal.ZERO);
        when(doctors.findByIdForUpdate(20L)).thenReturn(Optional.of(doctor));
        when(doctorAccounts.findByDoctorIdForUpdate(20L)).thenReturn(Optional.of(doctorAccount));
        when(doctorAccount.getAvailableBalance()).thenReturn(new BigDecimal("90.00"));
        when(doctorAccount.getOutstandingDebt()).thenReturn(BigDecimal.ZERO);
        when(platformAccounts.findByIdForUpdate((short) 1)).thenReturn(Optional.of(platformAccount));
        when(platformAccount.getBalance()).thenReturn(new BigDecimal("10.00"));

        CancellationFinancialLedgerService service = new CancellationFinancialLedgerService(doctors,
                doctorAccounts, doctorTransactions, platformAccounts, platformTransactions, allocations);
        service.finalizeRefund(payment, cancellation, 50L);

        InOrder locks = inOrder(doctors, doctorAccounts, platformAccounts);
        locks.verify(doctors).findByIdForUpdate(20L);
        locks.verify(doctorAccounts).findByDoctorIdForUpdate(20L);
        locks.verify(platformAccounts).findByIdForUpdate((short) 1);
    }

    @Test
    void reversalRestoresDebtRecoveredFromTheSameAllocation() {
        var patient = TestFixtures.user(1L, RoleName.PATIENT);
        var doctor = TestFixtures.doctor(20L, TestFixtures.user(2L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "General"));
        var appointment = appointment(patient, doctor);
        var policy = new CommissionPolicy(1L, new BigDecimal("10.00"),
                TestFixtures.user(3L, RoleName.ADMIN));
        var payment = new Payment(patient, new BigDecimal("500.00"), "Appointment", "MOCK",
                appointment, doctor, policy, new BigDecimal("10.00"),
                new BigDecimal("450.00"), new BigDecimal("50.00"));
        TestFixtures.setField(payment, "id", 41L);
        var cancellation = new AppointmentCancellation(appointment, payment, CancellationActor.SYSTEM,
                null, null, null, null, BigDecimal.ZERO, null, BigDecimal.ZERO,
                new BigDecimal("30.00"), new BigDecimal("70.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("500.00"), "System cancellation", null, null, null);
        var doctorAllocation = new PaymentAllocation(payment, appointment, doctor, policy,
                PaymentAllocationType.DOCTOR_EARNING, new BigDecimal("90.00"), new BigDecimal("450.00"));
        var platformAllocation = new PaymentAllocation(payment, appointment, doctor, policy,
                PaymentAllocationType.HAMYAR_COMMISSION, new BigDecimal("10.00"), new BigDecimal("50.00"));

        DoctorRepository doctors = mock(DoctorRepository.class);
        DoctorFinancialAccountRepository doctorAccounts = mock(DoctorFinancialAccountRepository.class);
        DoctorFinancialTransactionRepository doctorTransactions = mock(DoctorFinancialTransactionRepository.class);
        PlatformFinancialAccountRepository platformAccounts = mock(PlatformFinancialAccountRepository.class);
        PlatformFinancialTransactionRepository platformTransactions = mock(PlatformFinancialTransactionRepository.class);
        PaymentAllocationRepository allocations = mock(PaymentAllocationRepository.class);
        DoctorFinancialAccount doctorAccount = mock(DoctorFinancialAccount.class);
        PlatformFinancialAccount platformAccount = mock(PlatformFinancialAccount.class);

        when(allocations.existsByPaymentId(41L)).thenReturn(true);
        when(allocations.findByPaymentId(41L)).thenReturn(List.of(doctorAllocation, platformAllocation));
        when(doctorTransactions.findByReferenceTypeAndReferenceIdAndTransactionType(
                anyString(), anyLong(), any())).thenReturn(Optional.empty());
        when(doctorTransactions.sumBySourceAllocationAndType(eq(doctorAllocation),
                eq(DoctorFinancialTransaction.Type.DEBT_REPAID))).thenReturn(new BigDecimal("100.00"));
        when(doctors.findByIdForUpdate(20L)).thenReturn(Optional.of(doctor));
        when(doctorAccounts.findByDoctorIdForUpdate(20L)).thenReturn(Optional.of(doctorAccount));
        when(doctorAccount.getAvailableBalance()).thenReturn(new BigDecimal("350.00"));
        when(doctorAccount.getOutstandingDebt()).thenReturn(BigDecimal.ZERO);
        when(platformAccounts.findByIdForUpdate((short) 1)).thenReturn(Optional.of(platformAccount));
        BigDecimal[] platformBalance = {new BigDecimal("150.00")};
        when(platformAccount.getBalance()).thenAnswer(invocation -> platformBalance[0]);
        doAnswer(invocation -> {
            platformBalance[0] = invocation.getArgument(0);
            return null;
        }).when(platformAccount).applyBalance(any());

        var service = new CancellationFinancialLedgerService(doctors, doctorAccounts, doctorTransactions,
                platformAccounts, platformTransactions, allocations);
        service.finalizeRefund(payment, cancellation, 51L);

        verify(doctorAccount).applyBalances(new BigDecimal("0.00"), new BigDecimal("100.00"));
        org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("0.00"), platformBalance[0]);
        verify(platformTransactions).save(org.mockito.ArgumentMatchers.argThat(entry ->
                entry.getTransactionType() == PlatformFinancialTransaction.Type.REFUND_REVERSAL
                        && entry.getAmount().compareTo(new BigDecimal("100.00")) == 0));
        verify(doctorTransactions).save(org.mockito.ArgumentMatchers.argThat(entry ->
                entry.getTransactionType() == DoctorFinancialTransaction.Type.EARNING_REVERSAL
                        && entry.getAmount().compareTo(new BigDecimal("450.00")) == 0));
        verify(doctorTransactions).save(org.mockito.ArgumentMatchers.argThat(entry ->
                entry.getTransactionType() == DoctorFinancialTransaction.Type.DEBT_CREATED
                        && entry.getAmount().compareTo(new BigDecimal("100.00")) == 0));
    }

    private static Appointment appointment(ir.ArkByte.hamyar.user.domain.User patient, Doctor doctor) {
        var slot = TestFixtures.slot(30L, doctor);
        return TestFixtures.appointment(31L, patient, doctor, slot, null);
    }
}
