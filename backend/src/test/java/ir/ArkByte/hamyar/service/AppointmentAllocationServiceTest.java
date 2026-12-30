package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentAllocation;
import ir.ArkByte.hamyar.payment.domain.PaymentAllocationType;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialTransaction;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentAllocationRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.service.AppointmentAllocationService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AppointmentAllocationServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void postsDoctorNetAndPlatformCommissionOnTopOfNet() {
        User patient = TestFixtures.user(1L, RoleName.PATIENT);
        User admin = TestFixtures.user(99L, RoleName.ADMIN);
        User doctorUser = TestFixtures.user(2L, RoleName.DOCTOR);
        Doctor doctor = TestFixtures.doctor(20L, doctorUser,
                TestFixtures.specialty(1, "General"));
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        Appointment appointment = TestFixtures.appointment(50L, patient, doctor,
                TestFixtures.slot(40L, doctor), null);
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("12.00"), admin);
        appointment.snapshotFinancials(new BigDecimal("28000.00"), new BigDecimal("25000.00"),
                new BigDecimal("3000.00"), new BigDecimal("12.00"), policy);
        Payment payment = new Payment(patient, new BigDecimal("28000.00"), "Appointment payment",
                "INTERNAL_WALLET", appointment, doctor, policy, new BigDecimal("12.00"),
                new BigDecimal("25000.00"), new BigDecimal("3000.00"), PaymentFundingSource.WALLET);
        TestFixtures.setField(payment, "id", 51L);
        payment.approve(null, null, Instant.parse("2026-12-29T10:00:00Z"));

        DoctorRepository doctors = mock(DoctorRepository.class);
        UserRepository users = mock(UserRepository.class);
        DoctorFinancialAccountRepository doctorAccounts = mock(DoctorFinancialAccountRepository.class);
        DoctorFinancialTransactionRepository doctorTransactions = mock(DoctorFinancialTransactionRepository.class);
        PlatformFinancialAccountRepository platformAccounts = mock(PlatformFinancialAccountRepository.class);
        PlatformFinancialTransactionRepository platformTransactions = mock(PlatformFinancialTransactionRepository.class);
        PaymentAllocationRepository allocations = mock(PaymentAllocationRepository.class);
        DoctorFinancialAccount doctorAccount = mock(DoctorFinancialAccount.class);
        PlatformFinancialAccount platformAccount = mock(PlatformFinancialAccount.class);

        when(doctors.findByIdForUpdate(20L)).thenReturn(Optional.of(doctor));
        when(users.findActiveByIdForUpdate(doctorUser.getId())).thenReturn(Optional.of(true));
        when(doctorAccounts.findByDoctorIdForUpdate(20L)).thenReturn(Optional.of(doctorAccount));
        when(doctorAccount.getAvailableBalance()).thenReturn(new BigDecimal("0.00"));
        when(doctorAccount.getOutstandingDebt()).thenReturn(new BigDecimal("0.00"));
        when(platformAccounts.findByIdForUpdate((short) 1)).thenReturn(Optional.of(platformAccount));
        when(platformAccount.getBalance()).thenReturn(new BigDecimal("0.00"));

        AppointmentAllocationService service = new AppointmentAllocationService(doctors, users,
                doctorAccounts, doctorTransactions, platformAccounts, platformTransactions, allocations);

        service.allocate(payment);

        ArgumentCaptor<PaymentAllocation> allocationCaptor = ArgumentCaptor.forClass(PaymentAllocation.class);
        verify(allocations).saveAndFlush(allocationCaptor.capture());
        verify(allocations).save(allocationCaptor.capture());
        var savedAllocations = allocationCaptor.getAllValues();
        assertEquals(2, savedAllocations.size());
        PaymentAllocation doctorAllocation = savedAllocations.get(0);
        assertEquals(PaymentAllocationType.DOCTOR_EARNING, doctorAllocation.getAllocationType());
        assertEquals(new BigDecimal("100.00"), doctorAllocation.getRate());
        assertEquals(new BigDecimal("25000.00"), doctorAllocation.getAmount());
        PaymentAllocation platformAllocation = savedAllocations.get(1);
        assertEquals(PaymentAllocationType.HAMYAR_COMMISSION, platformAllocation.getAllocationType());
        assertEquals(new BigDecimal("12.00"), platformAllocation.getRate());
        assertEquals(new BigDecimal("3000.00"), platformAllocation.getAmount());

        verify(doctorAccount).applyBalances(new BigDecimal("25000.00"), new BigDecimal("0.00"));
        ArgumentCaptor<DoctorFinancialTransaction> doctorLedger =
                ArgumentCaptor.forClass(DoctorFinancialTransaction.class);
        verify(doctorTransactions).save(doctorLedger.capture());
        assertEquals(DoctorFinancialTransaction.Type.APPOINTMENT_EARNING,
                doctorLedger.getValue().getTransactionType());
        assertEquals(new BigDecimal("25000.00"), doctorLedger.getValue().getAmount());

        verify(platformAccount).applyBalance(new BigDecimal("3000.00"));
        ArgumentCaptor<PlatformFinancialTransaction> platformLedger =
                ArgumentCaptor.forClass(PlatformFinancialTransaction.class);
        verify(platformTransactions).save(platformLedger.capture());
        assertEquals(PlatformFinancialTransaction.Type.APPOINTMENT_COMMISSION,
                platformLedger.getValue().getTransactionType());
        assertEquals(new BigDecimal("3000.00"), platformLedger.getValue().getAmount());
    }

    @Test
    @SuppressWarnings("unchecked")
    void postsZeroCommissionWithoutPlatformLedgerEntry() {
        User patient = TestFixtures.user(1L, RoleName.PATIENT);
        User admin = TestFixtures.user(99L, RoleName.ADMIN);
        User doctorUser = TestFixtures.user(2L, RoleName.DOCTOR);
        Doctor doctor = TestFixtures.doctor(20L, doctorUser,
                TestFixtures.specialty(1, "General"));
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        Appointment appointment = TestFixtures.appointment(50L, patient, doctor,
                TestFixtures.slot(40L, doctor), null);
        CommissionPolicy policy = new CommissionPolicy(2L, BigDecimal.ZERO, admin);
        appointment.snapshotFinancials(new BigDecimal("25000.00"), new BigDecimal("25000.00"),
                new BigDecimal("0.00"), new BigDecimal("0.00"), policy);
        Payment payment = new Payment(patient, new BigDecimal("25000.00"), "Appointment payment",
                "INTERNAL_WALLET", appointment, doctor, policy, new BigDecimal("0.00"),
                new BigDecimal("25000.00"), new BigDecimal("0.00"), PaymentFundingSource.WALLET);
        TestFixtures.setField(payment, "id", 52L);
        payment.approve(null, null, Instant.parse("2026-12-29T10:00:00Z"));

        DoctorRepository doctors = mock(DoctorRepository.class);
        UserRepository users = mock(UserRepository.class);
        DoctorFinancialAccountRepository doctorAccounts = mock(DoctorFinancialAccountRepository.class);
        DoctorFinancialTransactionRepository doctorTransactions = mock(DoctorFinancialTransactionRepository.class);
        PlatformFinancialAccountRepository platformAccounts = mock(PlatformFinancialAccountRepository.class);
        PlatformFinancialTransactionRepository platformTransactions = mock(PlatformFinancialTransactionRepository.class);
        PaymentAllocationRepository allocations = mock(PaymentAllocationRepository.class);
        DoctorFinancialAccount doctorAccount = mock(DoctorFinancialAccount.class);
        PlatformFinancialAccount platformAccount = mock(PlatformFinancialAccount.class);

        when(doctors.findByIdForUpdate(20L)).thenReturn(Optional.of(doctor));
        when(users.findActiveByIdForUpdate(doctorUser.getId())).thenReturn(Optional.of(true));
        when(doctorAccounts.findByDoctorIdForUpdate(20L)).thenReturn(Optional.of(doctorAccount));
        when(doctorAccount.getAvailableBalance()).thenReturn(new BigDecimal("0.00"));
        when(doctorAccount.getOutstandingDebt()).thenReturn(new BigDecimal("0.00"));
        when(platformAccounts.findByIdForUpdate((short) 1)).thenReturn(Optional.of(platformAccount));
        when(platformAccount.getBalance()).thenReturn(new BigDecimal("0.00"));

        new AppointmentAllocationService(doctors, users, doctorAccounts, doctorTransactions,
                platformAccounts, platformTransactions, allocations).allocate(payment);

        ArgumentCaptor<PaymentAllocation> allocationCaptor = ArgumentCaptor.forClass(PaymentAllocation.class);
        verify(allocations).saveAndFlush(allocationCaptor.capture());
        verify(allocations).save(allocationCaptor.capture());
        var savedAllocations = allocationCaptor.getAllValues();
        assertEquals(new BigDecimal("25000.00"), savedAllocations.get(0).getAmount());
        assertEquals(new BigDecimal("0.00"), savedAllocations.get(1).getAmount());
        verify(platformTransactions, org.mockito.Mockito.never()).save(any());
        verify(platformAccount).applyBalance(new BigDecimal("0.00"));
    }
}
