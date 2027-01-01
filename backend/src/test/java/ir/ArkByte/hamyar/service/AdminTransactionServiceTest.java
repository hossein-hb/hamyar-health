package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.service.AdminTransactionService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

class AdminTransactionServiceTest {

    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final AdminTransactionService service = new AdminTransactionService(paymentRepository);

    @Test
    @SuppressWarnings("unchecked")
    void mapsExistingPaymentRelationsAndBoundsPageSize() {
        User patient = TestFixtures.user(41L, RoleName.PATIENT);
        Doctor doctor = TestFixtures.doctor(12L, TestFixtures.user(2L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "قلب"));
        Appointment appointment = TestFixtures.appointment(501L, patient, doctor,
                TestFixtures.slot(30L, doctor), null);
        Payment payment = new Payment(patient, new BigDecimal("400000.00"), "پرداخت نوبت",
                "MOCK", appointment, doctor, null, new BigDecimal("10.00"),
                new BigDecimal("360000.00"), new BigDecimal("40000.00"));
        TestFixtures.setField(payment, "id", 701L);
        TestFixtures.setField(payment, "createdAt", Instant.parse("2026-12-17T09:00:00Z"));
        payment.applyGatewayInit("AUTH-1", "REF-ALPHA-100", "http://localhost/callback");
        payment.approve(null, "REF-ALPHA-100", Instant.parse("2026-12-17T09:01:00Z"));

        when(paymentRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(payment), PageRequest.of(0, 100), 1));

        var page = service.list(PaymentPurpose.APPOINTMENT, PaymentStatus.APPROVED,
                null, null, 41L, 12L, 501L, "alpha", PageRequest.of(0, 500));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(paymentRepository).findAll(any(Specification.class), pageable.capture());
        assertEquals(100, pageable.getValue().getPageSize());

        assertEquals(1, page.content().size());
        var entry = page.content().getFirst();
        assertEquals(701L, entry.id());
        assertEquals(PaymentPurpose.APPOINTMENT, entry.purpose());
        assertEquals(PaymentStatus.APPROVED, entry.status());
        assertEquals(41L, entry.userId());
        assertEquals("کاربر 41", entry.userName());
        assertEquals(12L, entry.doctorId());
        assertEquals("کاربر 2", entry.doctorName());
        assertEquals(501L, entry.appointmentId());
        assertEquals("REF-ALPHA-100", entry.gatewayReference());
        assertEquals(1L, page.totalElements());
    }
}
