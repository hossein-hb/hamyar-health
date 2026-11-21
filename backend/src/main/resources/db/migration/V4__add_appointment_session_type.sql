
-- Store the concrete consultation type selected for each appointment.
ALTER TABLE appointments
    ADD COLUMN session_type_code VARCHAR(20);

-- Existing appointments inherit the concrete type from their slot.
UPDATE appointments a
SET session_type_code = s.session_type_code
FROM availability_slots s
WHERE s.id = a.slot_id;

-- Both values are now populated; enforce the required constraint.
ALTER TABLE appointments
    ALTER COLUMN session_type_code SET NOT NULL;

ALTER TABLE appointments
    ADD CONSTRAINT fk_appointments_session_type
    FOREIGN KEY (session_type_code)
    REFERENCES session_types (code);

ALTER TABLE appointments
    ADD CONSTRAINT ck_appointments_session_type
    CHECK (session_type_code IN ('IN_PERSON', 'VIRTUAL'));
