package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentAllocation;
import ir.ArkByte.hamyar.payment.domain.PaymentAllocationType;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.PlatformFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.RefundRequest;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentAllocationRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialAccountRepository;
import ir.ArkByte.hamyar.payment.repository.PlatformFinancialTransactionRepository;
import ir.ArkByte.hamyar.payment.service.CancellationFinancialLedgerService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RefundRequestLedgerTest {

    private static final Instant NOW = Instant.parse("2027-01-01T10:00:00Z");

    @Test
    void partialRefundRequestReversesDoctorAndPlatformProportionally() {
        User patient = TestFixtures.user(10L, RoleName.PATIENT);
        User admin = TestFixtures.user(99L, RoleName.ADMIN);
        Doctor doctor = TestFixtures.doctor(33L, TestFixtures.user(22L, RoleName.DOCTOR),
                TestFixtures.specialty(3, "Cardiology"));
        Appointment appointment = TestFixtures.appointment(601L, patient, doctor,
                TestFixtures.slot(44L, doctor), null);
        CommissionPolicy commission = new CommissionPolicy(1L, new BigDecimal("10.00"), admin);
        Payment payment = new Payment(patient, new BigDecimal("400000.00"), "Appointment payment",
                "MOCK", appointment, doctor, commission, new BigDecimal("10.00"),
                new BigDecimal("360000.00"), new BigDecimal("40000.00"));
        TestFixtures.setField(payment, "id", 501L);
        payment.approve(null, "REF-1", NOW);
        payment.reserveRefund(new BigDecimal("100000.00"));
        payment.completeRefund(new BigDecimal("100000.00"));
        RefundRequest request = new RefundRequest(payment, patient, new BigDecimal("100000.00"),
                "دلیل", "key-1");
        TestFixtures.setField(request, "id", 801L);

        DoctorRepository doctors = mock(DoctorRepository.class);
        DoctorFinancialAccountRepository doctorAccounts = mock(DoctorFinancialAccountRepository.class);
        DoctorFinancialTransactionRepository doctorTransactions =
                mock(DoctorFinancialTransactionRepository.class);
        PlatformFinancialAccountRepository platformAccounts =
                mock(PlatformFinancialAccountRepository.class);
        PlatformFinancialTransactionRepository platformTransactions =
                mock(PlatformFinancialTransactionRepository.class);
        PaymentAllocationRepository allocations = mock(PaymentAllocationRepository.class);

        PaymentAllocation doctorAllocation = mock(PaymentAllocation.class);
        when(doctorAllocation.getAllocationType()).thenReturn(PaymentAllocationType.DOCTOR_EARNING);
        when(doctorAllocation.getAmount()).thenReturn(new BigDecimal("360000.00"));
        PaymentAllocation platformAllocation = mock(PaymentAllocation.class);
        when(platformAllocation.getAllocationType())
                .thenReturn(PaymentAllocationType.HAMYAR_COMMISSION);
        when(platformAllocation.getAmount()).thenReturn(new BigDecimal("40000.00"));
        when(allocations.existsByPaymentId(501L)).thenReturn(true);
        when(allocations.findByPaymentId(501L)).thenReturn(List.of(doctorAllocation, platformAllocation));

        DoctorFinancialAccount doctorAccount = new DoctorFinancialAccount(doctor);
        doctorAccount.applyBalances(new BigDecimal("500000.00"), BigDecimal.ZERO.setScale(2));
        when(doctors.findByIdForUpdate(33L)).thenReturn(Optional.of(doctor));
        when(doctorAccounts.findByDoctorIdForUpdate(33L)).thenReturn(Optional.of(doctorAccount));

        PlatformFinancialAccount platformAccount = mock(PlatformFinancialAccount.class);
        when(platformAccount.getBalance()).thenReturn(new BigDecimal("100000.00"));
        when(platformAccounts.findByIdForUpdate((short) 1)).thenReturn(Optional.of(platformAccount));

        when(doctorTransactions.findByReferenceTypeAndReferenceIdAndTransactionType(
                "REFUND_REQUEST", 801L, DoctorFinancialTransaction.Type.EARNING_REVERSAL))
                .thenReturn(Optional.empty());
        when(platformTransactions.findByReferenceTypeAndReferenceIdAndTransactionType(
                "REFUND_REQUEST", 801L, PlatformFinancialTransaction.Type.COMMISSION_REVERSAL))
                .thenReturn(Optional.empty());
        when(doctorTransactions.sumAmountByPaymentIdAndType(501L,
                DoctorFinancialTransaction.Type.EARNING_REVERSAL))
                .thenReturn(BigDecimal.ZERO.setScale(2));
        when(platformTransactions.sumAmountByPaymentIdAndType(501L,
                PlatformFinancialTransaction.Type.COMMISSION_REVERSAL))
                .thenReturn(BigDecimal.ZERO.setScale(2));
        when(platformTransactions.sumAmountByPaymentIdAndType(501L,
                PlatformFinancialTransaction.Type.REFUND_REVERSAL))
                .thenReturn(BigDecimal.ZERO.setScale(2));

        CancellationFinancialLedgerService service = new CancellationFinancialLedgerService(
                doctors, doctorAccounts, doctorTransactions, platformAccounts,
                platformTransactions, allocations);

        service.finalizeRefundRequest(payment, request);

        ArgumentCaptor<DoctorFinancialTransaction> doctorEntry =
                ArgumentCaptor.forClass(DoctorFinancialTransaction.class);
        verify(doctorTransactions, times(1)).save(doctorEntry.capture());
        assertEquals(DoctorFinancialTransaction.Type.EARNING_REVERSAL,
                doctorEntry.getValue().getTransactionType());
        assertEquals(new BigDecimal("90000.00"), doctorEntry.getValue().getAmount());
        assertEquals(new BigDecimal("410000.00"), doctorEntry.getValue().getAvailableBalanceAfter());
        assertEquals(new BigDecimal("410000.00"), doctorAccount.getAvailableBalance());
        assertEquals(BigDecimal.ZERO.setScale(2), doctorAccount.getOutstandingDebt());

        ArgumentCaptor<PlatformFinancialTransaction> platformEntry =
                ArgumentCaptor.forClass(PlatformFinancialTransaction.class);
        verify(platformTransactions, times(1)).save(platformEntry.capture());
        assertEquals(PlatformFinancialTransaction.Type.COMMISSION_REVERSAL,
                platformEntry.getValue().getTransactionType());
        assertEquals(new BigDecimal("10000.00"), platformEntry.getValue().getAmount());
        verify(platformAccount).applyBalance(new BigDecimal("90000.00"));
        verify(doctorAccounts).save(doctorAccount);
        verify(platformAccounts).save(platformAccount);
        verify(doctorTransactions, never()).save(org.mockito.ArgumentMatchers.argThat(
                entry -> entry.getTransactionType() == DoctorFinancialTransaction.Type.DEBT_CREATED));
    }
}
