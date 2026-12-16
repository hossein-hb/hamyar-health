-- Automatic payment-hold expiry scheduler: remember when the patient was notified for an expired
-- hold so each appointment produces exactly one expiry notification.
ALTER TABLE appointments
    ADD COLUMN payment_expiry_notified_at TIMESTAMPTZ;

-- Existing EXPIRED rows (for example in development databases) are marked as already handled so
-- the new scheduler does not send them a sudden notification after the upgrade. No other column of
-- those rows is touched.
UPDATE appointments
   SET payment_expiry_notified_at = COALESCE(updated_at, now())
 WHERE status = 'EXPIRED'
   AND payment_expiry_notified_at IS NULL;

CREATE INDEX ix_appt_payment_expiry_notify
    ON appointments (payment_expires_at, id)
    WHERE status = 'EXPIRED'
      AND payment_expires_at IS NOT NULL
      AND payment_expiry_notified_at IS NULL;

ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type CHECK (type IN (
    'REMINDER_DUE', 'APPOINTMENT_BOOKED', 'APPOINTMENT_RESCHEDULED', 'APPOINTMENT_CANCELLED',
    'APPOINTMENT_COMPLETED', 'DOCTOR_VERIFIED', 'DOCTOR_REJECTED', 'TEST', 'OTP',
    'TICKET_UPDATED', 'APPOINTMENT_PAYMENT_EXPIRED'));
