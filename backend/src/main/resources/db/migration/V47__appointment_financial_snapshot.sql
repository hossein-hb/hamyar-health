-- Appointment financial snapshot for the add-on commission model.
-- The doctor's configured fee is the NET amount the doctor must earn. The platform commission is
-- calculated on that NET fee and added to it; the patient pays the GROSS price.
-- `appointments.price_amount` now represents the GROSS payable amount for new appointments.
-- Legacy appointments keep all new snapshot columns NULL and are never reinterpreted.

ALTER TABLE appointments
    ADD COLUMN doctor_net_amount NUMERIC(19,2),
    ADD COLUMN commission_amount NUMERIC(19,2),
    ADD COLUMN commission_rate NUMERIC(5,2),
    ADD COLUMN commission_policy_id BIGINT
        REFERENCES commission_policies (id) ON DELETE RESTRICT;

ALTER TABLE appointments
    ADD CONSTRAINT ck_appointments_financial_snapshot CHECK (
        (doctor_net_amount IS NULL AND commission_amount IS NULL
            AND commission_rate IS NULL AND commission_policy_id IS NULL)
        OR
        (doctor_net_amount IS NOT NULL AND commission_amount IS NOT NULL
            AND commission_rate IS NOT NULL AND commission_policy_id IS NOT NULL
            AND doctor_net_amount > 0.00
            AND commission_amount >= 0.00
            AND commission_rate >= 0.00 AND commission_rate < 100.00
            AND price_amount IS NOT NULL
            AND price_amount = doctor_net_amount + commission_amount)
    );

-- The booking-time financial terms are immutable; a later commission policy change or doctor fee
-- change must never alter an existing appointment's price or split.
CREATE FUNCTION fn_hamyar_protect_appointment_financial_snapshot() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.price_amount IS DISTINCT FROM OLD.price_amount
       OR NEW.price_currency IS DISTINCT FROM OLD.price_currency
       OR NEW.doctor_net_amount IS DISTINCT FROM OLD.doctor_net_amount
       OR NEW.commission_amount IS DISTINCT FROM OLD.commission_amount
       OR NEW.commission_rate IS DISTINCT FROM OLD.commission_rate
       OR NEW.commission_policy_id IS DISTINCT FROM OLD.commission_policy_id THEN
        RAISE EXCEPTION 'Appointment financial snapshot is immutable';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_appointments_financial_snapshot_immutable
    BEFORE UPDATE ON appointments
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_protect_appointment_financial_snapshot();
