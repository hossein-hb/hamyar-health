-- Phase 3.5: move the legacy free-text clinic data of existing doctors into the new addresses
-- table without losing anything.
--
-- The city is deliberately left NULL: a free-text line such as "Tehran, Valiasr St" cannot be
-- mapped to a seeded city reliably, and guessing would associate a doctor with the wrong place.
-- The original text is kept in addresses.address_line, the legacy columns stay untouched, and the
-- API keeps returning the composed/legacy clinicAddress.
DO $$
DECLARE
    r     RECORD;
    v_new BIGINT;
BEGIN
    FOR r IN
        SELECT id, clinic_address, latitude, longitude
          FROM doctors
         WHERE address_id IS NULL
           AND (clinic_address IS NOT NULL OR latitude IS NOT NULL)
    LOOP
        INSERT INTO addresses (address_line, latitude, longitude)
        VALUES (NULLIF(btrim(r.clinic_address), ''), r.latitude, r.longitude)
        RETURNING id INTO v_new;

        UPDATE doctors SET address_id = v_new WHERE id = r.id;
    END LOOP;
END $$;
