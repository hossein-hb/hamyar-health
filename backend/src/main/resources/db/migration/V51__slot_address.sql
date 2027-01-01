-- Stage 2: a slot may point to one of the doctor's saved addresses.
-- The legacy location_address text and ck_slots_type_details stay unchanged; address_id is
-- optional so existing slots and legacy free-text clients keep working.
ALTER TABLE availability_slots
    ADD COLUMN address_id BIGINT;

ALTER TABLE availability_slots
    ADD CONSTRAINT fk_availability_slots_address FOREIGN KEY (address_id)
        REFERENCES addresses (id) ON DELETE RESTRICT;

CREATE INDEX ix_availability_slots_address ON availability_slots (address_id);
