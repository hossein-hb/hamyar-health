-- Stage 1 of the structured doctor address list: each address row belongs to exactly one doctor
-- (Doctor 1-N Address). The legacy one-to-one link doctors.address_id stays for now; it is
-- dropped in a later stage after the slot flow moves to address_id.

ALTER TABLE addresses
    ADD COLUMN doctor_id  BIGINT,
    ADD COLUMN label      VARCHAR(80),
    ADD COLUMN phone      VARCHAR(20),
    ADD COLUMN is_primary BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE addresses
    ADD CONSTRAINT fk_addresses_doctor FOREIGN KEY (doctor_id)
        REFERENCES doctors (id) ON DELETE CASCADE;

-- Guard 1: an address row shared by more than one doctor cannot be owned by exactly one doctor.
-- Fail loudly instead of picking an owner and losing the other link.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
          FROM doctors
         WHERE address_id IS NOT NULL
         GROUP BY address_id
        HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'Some addresses rows are linked from more than one doctor; split them manually before applying this migration';
    END IF;
END $$;

-- Guard 2: an address row not linked from any doctor has no owner to backfill.
-- Fail loudly instead of dropping or guessing.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
          FROM addresses a
         WHERE NOT EXISTS (SELECT 1 FROM doctors d WHERE d.address_id = a.id)
    ) THEN
        RAISE EXCEPTION 'Some addresses rows are not linked from any doctor; link or remove them manually before applying this migration';
    END IF;
END $$;

-- Backfill the owner from the legacy one-to-one link; that address is the doctor's primary one.
UPDATE addresses a
   SET doctor_id = d.id,
       is_primary = TRUE
  FROM doctors d
 WHERE d.address_id = a.id;

ALTER TABLE addresses ALTER COLUMN doctor_id SET NOT NULL;

CREATE INDEX ix_addresses_doctor ON addresses (doctor_id);
CREATE UNIQUE INDEX uq_addresses_one_primary ON addresses (doctor_id) WHERE is_primary;
