-- Structured doctor address (phase 3.5), family-contact email verification (phase 4) and the
-- optimistic-locking columns of phase 2. Every change is additive: the legacy
-- doctors.clinic_address / latitude / longitude columns stay and keep serving the API contract.

-- ---------------------------------------------------------------------------
-- Geography reference tables
-- ---------------------------------------------------------------------------
CREATE TABLE provinces (
    id         BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       VARCHAR(80) NOT NULL,
    code       VARCHAR(10),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_provinces_name UNIQUE (name),
    CONSTRAINT uq_provinces_code UNIQUE (code),
    CONSTRAINT ck_provinces_name CHECK (length(btrim(name)) > 0)
);

CREATE TABLE cities (
    id          BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    province_id BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_cities_province_name UNIQUE (province_id, name),
    CONSTRAINT fk_cities_province FOREIGN KEY (province_id) REFERENCES provinces (id) ON DELETE CASCADE,
    CONSTRAINT ck_cities_name CHECK (length(btrim(name)) > 0)
);
CREATE INDEX ix_cities_province ON cities (province_id);

-- ---------------------------------------------------------------------------
-- Doctor address
-- ---------------------------------------------------------------------------
CREATE TABLE addresses (
    id          BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    city_id     BIGINT,
    district    VARCHAR(80),
    -- Case- and space-insensitive form of the district, filled by the service so that the filter
    -- can use a plain indexed column instead of a per-row function.
    district_key VARCHAR(80),
    address_line VARCHAR(255),
    postal_code VARCHAR(10),
    latitude    DECIMAL(9,6),
    longitude   DECIMAL(9,6),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_addresses_city FOREIGN KEY (city_id) REFERENCES cities (id) ON DELETE SET NULL,
    CONSTRAINT ck_addresses_district CHECK (district IS NULL OR length(btrim(district)) > 0),
    CONSTRAINT ck_addresses_line CHECK (address_line IS NULL OR length(btrim(address_line)) > 0),
    CONSTRAINT ck_addresses_postal_code CHECK (postal_code IS NULL OR postal_code ~ '^[0-9]{10}$'),
    CONSTRAINT ck_addresses_latitude CHECK (latitude IS NULL OR latitude BETWEEN -90 AND 90),
    CONSTRAINT ck_addresses_longitude CHECK (longitude IS NULL OR longitude BETWEEN -180 AND 180),
    CONSTRAINT ck_addresses_coords_pair CHECK ((latitude IS NULL) = (longitude IS NULL))
);
CREATE INDEX ix_addresses_city ON addresses (city_id);
CREATE INDEX ix_addresses_city_district ON addresses (city_id, district_key);
CREATE INDEX ix_addresses_district_key ON addresses (district_key) WHERE district_key IS NOT NULL;

ALTER TABLE doctors ADD COLUMN address_id BIGINT;
ALTER TABLE doctors ADD CONSTRAINT fk_doctors_address FOREIGN KEY (address_id)
    REFERENCES addresses (id) ON DELETE SET NULL;
CREATE INDEX ix_doctors_address ON doctors (address_id) WHERE address_id IS NOT NULL;

-- ---------------------------------------------------------------------------
-- Optimistic locking on the rows edited concurrently (phase 2.4)
-- ---------------------------------------------------------------------------
ALTER TABLE doctors ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE availability_slots ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE appointments ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- ---------------------------------------------------------------------------
-- Family contacts: email is the only channel, so it is mandatory and verified by its owner
-- ---------------------------------------------------------------------------
UPDATE family_contacts SET email = lower(btrim(email)) WHERE email IS NOT NULL;
ALTER TABLE family_contacts DROP CONSTRAINT ck_family_contact_channel;
ALTER TABLE family_contacts DROP CONSTRAINT ck_family_contact_email;
ALTER TABLE family_contacts ALTER COLUMN email SET NOT NULL;
ALTER TABLE family_contacts ADD CONSTRAINT ck_family_contact_email CHECK (
    email = lower(email) AND position('@' IN email) > 1 AND length(btrim(email)) > 3);

ALTER TABLE family_contacts
    ADD COLUMN verification_status VARCHAR(20) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    ADD COLUMN verification_token_hash VARCHAR(64),
    ADD COLUMN verification_token_expires_at TIMESTAMPTZ,
    ADD COLUMN verification_last_sent_at TIMESTAMPTZ,
    ADD COLUMN verified_at TIMESTAMPTZ;
ALTER TABLE family_contacts ADD CONSTRAINT ck_family_contact_verification CHECK (
    verification_status IN ('PENDING_VERIFICATION', 'VERIFIED', 'REVOKED', 'EXPIRED'));
ALTER TABLE family_contacts ADD CONSTRAINT ck_family_contact_verified_at
    CHECK (verification_status <> 'VERIFIED' OR verified_at IS NOT NULL);
ALTER TABLE family_contacts ADD CONSTRAINT uq_family_contact_verification_token
    UNIQUE (verification_token_hash);
CREATE INDEX ix_family_contacts_status ON family_contacts (verification_status);

-- ---------------------------------------------------------------------------
-- Notification settings and delivery log: EMAIL is the only channel (decision 4)
-- ---------------------------------------------------------------------------
UPDATE notification_settings SET channel = 'EMAIL' WHERE channel = 'SMS';
ALTER TABLE notification_settings DROP CONSTRAINT ck_notif_channel;
ALTER TABLE notification_settings ADD CONSTRAINT ck_notif_channel CHECK (channel = 'EMAIL');

UPDATE notification_deliveries SET channel = 'EMAIL' WHERE channel = 'SMS';
ALTER TABLE notification_deliveries DROP CONSTRAINT ck_delivery_channel;
ALTER TABLE notification_deliveries ADD CONSTRAINT ck_delivery_channel CHECK (channel = 'EMAIL');

-- Deliveries are no longer tied to a reminder: appointment and verification messages are recorded
-- too, so reminder_id becomes nullable and the message type is stored explicitly.
ALTER TABLE notification_deliveries ALTER COLUMN reminder_id DROP NOT NULL;
ALTER TABLE notification_deliveries
    ADD COLUMN notification_type VARCHAR(30) NOT NULL DEFAULT 'REMINDER',
    ADD COLUMN recipient_email VARCHAR(254);
ALTER TABLE notification_deliveries ADD CONSTRAINT ck_delivery_type CHECK (
    notification_type IN ('REMINDER', 'APPOINTMENT_BOOKED', 'APPOINTMENT_RESCHEDULED',
        'APPOINTMENT_CANCELLED', 'VERIFICATION', 'TEST'));
CREATE INDEX ix_delivery_contact_created ON notification_deliveries (family_contact_id, created_at DESC);
CREATE INDEX ix_delivery_type ON notification_deliveries (notification_type, created_at DESC);

-- ---------------------------------------------------------------------------
-- Query indexes asked for by the review (email/national_id already have unique indexes)
-- ---------------------------------------------------------------------------
CREATE INDEX ix_reminders_remind_at ON reminders (remind_at) WHERE remind_at IS NOT NULL;
CREATE INDEX ix_appt_status_start ON appointments (status, start_at);
CREATE INDEX ix_family_contacts_email ON family_contacts (email);
