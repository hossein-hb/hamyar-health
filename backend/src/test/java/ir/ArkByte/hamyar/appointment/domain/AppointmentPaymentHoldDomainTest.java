package ir.ArkByte.hamyar.appointment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ErrorCodes;
import org.junit.jupiter.api.Test;

class AppointmentPaymentHoldDomainTest {

    private static final Instant START = Instant.parse("2035-01-01T10:00:00Z");
    private static final Instant END = Instant.parse("2035-01-01T10:30:00Z");

    @Test
    void confirmAfterPaymentMovesPendingPaymentToConfirmed() {
        Appointment appointment = pendingPayment(Instant.parse("2035-01-01T09:15:00Z"));

        appointment.confirmAfterPayment();

        assertEquals(AppointmentStatus.CONFIRMED, appointment.getStatus());
    }

    @Test
    void expireMovesPendingPaymentToExpired() {
        Appointment appointment = pendingPayment(Instant.parse("2035-01-01T09:15:00Z"));

        appointment.expire();

        assertEquals(AppointmentStatus.EXPIRED, appointment.getStatus());
    }

    @Test
    void cancelFromPendingPaymentMovesToCancelledAndRecordsActorAndReason() {
        Appointment appointment = pendingPayment(Instant.parse("2035-01-01T09:15:00Z"));
        Instant cancelledAt = Instant.parse("2035-01-01T09:05:00Z");
        var patient = new ir.ArkByte.hamyar.user.domain.User("p@example.com", "hash", "بیمار",
                "0012345678", new ir.ArkByte.hamyar.user.domain.Role((short) 1,
                        ir.ArkByte.hamyar.user.domain.RoleName.PATIENT));

        appointment.cancelFromPendingPayment(cancelledAt, patient, "انصراف");

        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        assertEquals(cancelledAt, appointment.getCancelledAt());
        assertEquals(patient, appointment.getCancelledBy());
        assertEquals("انصراف", appointment.getCancellationReason());
    }

    @Test
    void cancelFromPendingPaymentRejectsMissingInstant() {
        Appointment appointment = pendingPayment(Instant.parse("2035-01-01T09:15:00Z"));

        assertThrows(IllegalArgumentException.class,
                () -> appointment.cancelFromPendingPayment(null, null, null));
        assertEquals(AppointmentStatus.PENDING_PAYMENT, appointment.getStatus());
    }

    @Test
    void transitionsRejectEveryNonPendingPaymentStatusWithBiz004() {
        for (AppointmentStatus status : AppointmentStatus.values()) {
            if (status == AppointmentStatus.PENDING_PAYMENT) {
                continue;
            }
            Appointment appointment = appointment(status);
            appointment.setPaymentExpiresAt(Instant.parse("2035-01-01T09:15:00Z"));

            ConflictException confirm = assertThrows(ConflictException.class, appointment::confirmAfterPayment);
            assertEquals(ErrorCodes.INVALID_STATE, confirm.getCode());
            assertEquals(status, appointment.getStatus());

            ConflictException expire = assertThrows(ConflictException.class, appointment::expire);
            assertEquals(ErrorCodes.INVALID_STATE, expire.getCode());
            assertEquals(status, appointment.getStatus());

            ConflictException cancel = assertThrows(ConflictException.class,
                    () -> appointment.cancelFromPendingPayment(Instant.parse("2035-01-01T09:10:00Z"),
                            null, null));
            assertEquals(ErrorCodes.INVALID_STATE, cancel.getCode());
            assertEquals(status, appointment.getStatus());
            assertNull(appointment.getCancelledAt());
        }
    }

    @Test
    void paymentWindowIsOpenOnlyForPendingPaymentBeforeDeadlineUsingFixedClock() {
        Instant expiresAt = Instant.parse("2035-01-01T09:15:00Z");
        Appointment appointment = pendingPayment(expiresAt);

        Clock before = Clock.fixed(expiresAt.minusSeconds(1), ZoneOffset.UTC);
        Clock exact = Clock.fixed(expiresAt, ZoneOffset.UTC);
        Clock after = Clock.fixed(expiresAt.plusSeconds(1), ZoneOffset.UTC);

        assertTrue(appointment.isPaymentWindowOpen(before.instant()));
        assertFalse(appointment.isPaymentWindowOpen(exact.instant()));
        assertFalse(appointment.isPaymentWindowOpen(after.instant()));
    }

    @Test
    void paymentWindowIsClosedOutsidePendingPaymentOrWithoutDeadline() {
        Instant now = Instant.parse("2035-01-01T09:00:00Z");
        Appointment pending = pendingPayment(Instant.parse("2035-01-01T09:15:00Z"));
        assertTrue(pending.isPaymentWindowOpen(now));

        pending.setPaymentExpiresAt(null);
        assertFalse(pending.isPaymentWindowOpen(now));

        Appointment confirmed = appointment(AppointmentStatus.CONFIRMED);
        confirmed.setPaymentExpiresAt(Instant.parse("2035-01-01T09:15:00Z"));
        assertFalse(confirmed.isPaymentWindowOpen(now));

        Appointment expired = appointment(AppointmentStatus.EXPIRED);
        expired.setPaymentExpiresAt(Instant.parse("2035-01-01T09:15:00Z"));
        assertFalse(expired.isPaymentWindowOpen(now));
        assertFalse(pending.isPaymentWindowOpen(null));
    }

    private static Appointment pendingPayment(Instant expiresAt) {
        Appointment appointment = appointment(AppointmentStatus.PENDING_PAYMENT);
        appointment.setPaymentExpiresAt(expiresAt);
        appointment.snapshotPrice(new BigDecimal("100000.00"));
        return appointment;
    }

    private static Appointment appointment(AppointmentStatus status) {
        Appointment appointment = new Appointment(null, null, null, START, END, ConsultationType.VIRTUAL);
        appointment.setStatus(status);
        return appointment;
    }
}
