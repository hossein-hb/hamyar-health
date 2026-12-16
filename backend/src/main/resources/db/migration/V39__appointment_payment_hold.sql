-- Appointment payment hold: unpaid reservations wait as PENDING_PAYMENT and expire to EXPIRED.
-- Existing rows and their statuses are left unchanged; payment_expires_at stays NULL for legacy data.

ALTER TABLE appointments
    ADD COLUMN payment_expires_at TIMESTAMPTZ;

ALTER TABLE appointments
    DROP CONSTRAINT ck_appointments_status;
ALTER TABLE appointments
    ADD CONSTRAINT ck_appointments_status
    CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED', 'COMPLETED', 'PENDING_PAYMENT', 'EXPIRED'));

-- A PENDING_PAYMENT appointment holds its slot and the patient/doctor time window just like
-- PENDING and CONFIRMED do. EXPIRED, CANCELLED and COMPLETED remain non-active.
ALTER TABLE appointments
    DROP CONSTRAINT ex_appt_no_doctor_overlap;
ALTER TABLE appointments
    ADD CONSTRAINT ex_appt_no_doctor_overlap EXCLUDE USING gist (
        doctor_id WITH =,
        tstzrange(start_at, end_at) WITH &&
    ) WHERE (status IN ('PENDING', 'CONFIRMED', 'PENDING_PAYMENT'));

ALTER TABLE appointments
    DROP CONSTRAINT ex_appt_no_patient_overlap;
ALTER TABLE appointments
    ADD CONSTRAINT ex_appt_no_patient_overlap EXCLUDE USING gist (
        patient_id WITH =,
        tstzrange(start_at, end_at) WITH &&
    ) WHERE (status IN ('PENDING', 'CONFIRMED', 'PENDING_PAYMENT'));

DROP INDEX uq_appt_active_slot;
CREATE UNIQUE INDEX uq_appt_active_slot ON appointments (slot_id)
    WHERE status IN ('PENDING', 'CONFIRMED', 'PENDING_PAYMENT');

ALTER TABLE appointments
    ADD CONSTRAINT ck_appointments_pending_payment_hold
    CHECK (status <> 'PENDING_PAYMENT'
        OR (payment_expires_at IS NOT NULL AND price_amount IS NOT NULL));

CREATE INDEX ix_appt_payment_due ON appointments (payment_expires_at, id)
    WHERE status = 'PENDING_PAYMENT';
