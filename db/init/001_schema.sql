-- Hamyar - PostgreSQL schema v1 (task B1-07)
-- Target: PostgreSQL 16.14 (verified on postgres:16-alpine). Requires the btree_gist
-- extension: the EXCLUDE constraints below combine = on ids with && on time ranges.
-- Executed automatically by the official postgres image ONLY when the data
-- volume is empty (first start). See docs/B1-15-docker-setup.md.

CREATE EXTENSION IF NOT EXISTS btree_gist;  -- needed for EXCLUDE constraints

-- ---------------------------------------------------------------------------
-- Reference tables
-- ---------------------------------------------------------------------------
CREATE TABLE roles (
    id   SMALLINT    PRIMARY KEY,
    name VARCHAR(20) NOT NULL UNIQUE,
    CONSTRAINT ck_roles_name CHECK (name IN ('PATIENT', 'ELDERLY', 'DOCTOR', 'ADMIN'))
);

CREATE TABLE session_types (
    code         VARCHAR(20) PRIMARY KEY,
    display_name VARCHAR(40) NOT NULL,
    CONSTRAINT ck_session_types_code CHECK (code IN ('IN_PERSON', 'VIRTUAL'))
);

CREATE TABLE specialties (
    id   INTEGER     GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(80) NOT NULL UNIQUE
);

-- ---------------------------------------------------------------------------
-- Users and doctors
-- ---------------------------------------------------------------------------
CREATE TABLE users (
    id            BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,          -- BCrypt hash, never plain text
    full_name     VARCHAR(120) NOT NULL,
    phone         VARCHAR(20),
    role_id       SMALLINT     NOT NULL REFERENCES roles (id) ON DELETE RESTRICT,
    is_active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_email_lower CHECK (email = lower(email) AND position('@' IN email) > 1),
    CONSTRAINT ck_users_full_name CHECK (length(btrim(full_name)) > 0)
);
CREATE INDEX ix_users_role_id ON users (role_id);

CREATE TABLE doctors (
    id                      BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id                 BIGINT      NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    specialty_id            INTEGER     NOT NULL REFERENCES specialties (id) ON DELETE RESTRICT,
    license_number          VARCHAR(50) NOT NULL,
    bio                     TEXT,
    is_accepting_bookings   BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_doctors_user_id UNIQUE (user_id),          -- 1 user : 0..1 doctor profile
    CONSTRAINT uq_doctors_license UNIQUE (license_number)
);
CREATE INDEX ix_doctors_specialty_id ON doctors (specialty_id);

-- ---------------------------------------------------------------------------
-- Availability and appointments
-- ---------------------------------------------------------------------------
CREATE TABLE availability_slots (
    id               BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    doctor_id        BIGINT       NOT NULL REFERENCES doctors (id) ON DELETE RESTRICT,
    start_at         TIMESTAMPTZ  NOT NULL,
    end_at           TIMESTAMPTZ  NOT NULL,
    session_type_code VARCHAR(20) NOT NULL REFERENCES session_types (code),
    location_address VARCHAR(255),                 -- IN_PERSON only
    meeting_url      VARCHAR(500),                 -- VIRTUAL only
    is_open          BOOLEAN      NOT NULL DEFAULT TRUE,   -- doctor can close a slot
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_slots_time_order CHECK (end_at > start_at),
    CONSTRAINT ck_slots_type_details CHECK (
        (session_type_code = 'IN_PERSON'
            AND location_address IS NOT NULL AND length(btrim(location_address)) > 0
            AND meeting_url IS NULL)
        OR
        (session_type_code = 'VIRTUAL'
            AND meeting_url IS NOT NULL AND meeting_url ~ '^https://[^[:space:]]+$'
            AND location_address IS NULL)
    ),
    -- target for the composite FK from appointments (keeps copied times consistent)
    CONSTRAINT uq_slots_id_doctor_time UNIQUE (id, doctor_id, start_at, end_at),
    -- a doctor cannot have two overlapping open slots (half-open ranges: back-to-back is allowed)
    CONSTRAINT ex_slots_no_doctor_overlap EXCLUDE USING gist (
        doctor_id WITH =,
        tstzrange(start_at, end_at) WITH &&
    ) WHERE (is_open)
);
CREATE INDEX ix_slots_doctor_start ON availability_slots (doctor_id, start_at);
CREATE INDEX ix_slots_open_start   ON availability_slots (start_at) WHERE is_open;

CREATE TABLE appointments (
    id                      BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    patient_id              BIGINT       NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    doctor_id               BIGINT       NOT NULL,
    slot_id                 BIGINT       NOT NULL,
    start_at                TIMESTAMPTZ  NOT NULL,   -- copy of slot time, DB-enforced by composite FK
    end_at                  TIMESTAMPTZ  NOT NULL,
    status                  VARCHAR(15)  NOT NULL DEFAULT 'PENDING',
    reason                  VARCHAR(500),
    cancelled_at            TIMESTAMPTZ,
    cancelled_by_user_id    BIGINT       REFERENCES users (id) ON DELETE RESTRICT,
    cancellation_reason     VARCHAR(255),
    rescheduled_from_id     BIGINT       REFERENCES appointments (id) ON DELETE RESTRICT,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_appointments_slot FOREIGN KEY (slot_id, doctor_id, start_at, end_at)
        REFERENCES availability_slots (id, doctor_id, start_at, end_at) ON DELETE RESTRICT,
    CONSTRAINT ck_appointments_status CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED', 'COMPLETED')),
    CONSTRAINT ck_appointments_cancel CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL)),
    CONSTRAINT ck_appointments_not_self_resched CHECK (rescheduled_from_id IS NULL OR rescheduled_from_id <> id),
    -- one active appointment per slot
    -- (partial unique index below)
    -- a doctor cannot be in two active appointments at once
    CONSTRAINT ex_appt_no_doctor_overlap EXCLUDE USING gist (
        doctor_id WITH =,
        tstzrange(start_at, end_at) WITH &&
    ) WHERE (status IN ('PENDING', 'CONFIRMED')),
    -- a patient cannot be in two active appointments at once
    CONSTRAINT ex_appt_no_patient_overlap EXCLUDE USING gist (
        patient_id WITH =,
        tstzrange(start_at, end_at) WITH &&
    ) WHERE (status IN ('PENDING', 'CONFIRMED'))
);
CREATE UNIQUE INDEX uq_appt_active_slot ON appointments (slot_id)
    WHERE status IN ('PENDING', 'CONFIRMED');
CREATE INDEX ix_appt_patient_start ON appointments (patient_id, start_at);
CREATE INDEX ix_appt_doctor_start  ON appointments (doctor_id, start_at);
CREATE INDEX ix_appt_slot_id       ON appointments (slot_id);

-- ---------------------------------------------------------------------------
-- Reminders
-- ---------------------------------------------------------------------------
CREATE TABLE reminders (
    id             BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id        BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    appointment_id BIGINT       REFERENCES appointments (id) ON DELETE CASCADE,
    title          VARCHAR(150) NOT NULL,
    description    TEXT,
    remind_at      TIMESTAMPTZ,                   -- NULL allowed only for unconfirmed AI drafts
    status         VARCHAR(15)  NOT NULL DEFAULT 'CONFIRMED',
    source         VARCHAR(15)  NOT NULL DEFAULT 'MANUAL',
    original_text  TEXT,                          -- user's natural-language input (AI_PARSED only)
    notify_family  BOOLEAN      NOT NULL DEFAULT FALSE,
    confirmed_at   TIMESTAMPTZ,
    completed_at   TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_reminders_status CHECK (status IN ('DRAFT', 'CONFIRMED', 'COMPLETED', 'CANCELLED', 'REJECTED')),
    CONSTRAINT ck_reminders_source CHECK (source IN ('MANUAL', 'AI_PARSED', 'APPOINTMENT')),
    CONSTRAINT ck_reminders_title  CHECK (length(btrim(title)) > 0),
    CONSTRAINT ck_reminders_time_required CHECK (status IN ('DRAFT', 'REJECTED') OR remind_at IS NOT NULL),
    CONSTRAINT ck_reminders_confirmed_at CHECK (status NOT IN ('CONFIRMED', 'COMPLETED') OR confirmed_at IS NOT NULL),
    CONSTRAINT ck_reminders_completed_at CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL)),
    CONSTRAINT ck_reminders_draft_is_ai CHECK (status NOT IN ('DRAFT', 'REJECTED') OR source = 'AI_PARSED'),
    CONSTRAINT ck_reminders_ai_text CHECK (source <> 'AI_PARSED' OR original_text IS NOT NULL),
    CONSTRAINT ck_reminders_appt_link CHECK ((source = 'APPOINTMENT') = (appointment_id IS NOT NULL))
);
CREATE INDEX ix_reminders_user_time ON reminders (user_id, remind_at);
CREATE INDEX ix_reminders_user_status ON reminders (user_id, status);
CREATE INDEX ix_reminders_due ON reminders (remind_at) WHERE status = 'CONFIRMED';
CREATE INDEX ix_reminders_appointment ON reminders (appointment_id) WHERE appointment_id IS NOT NULL;

-- ---------------------------------------------------------------------------
-- Family contacts, consent and delivery history
-- ---------------------------------------------------------------------------
CREATE TABLE family_contacts (
    id           BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id      BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,  -- owner
    full_name    VARCHAR(120) NOT NULL,
    relationship VARCHAR(40),
    phone        VARCHAR(20),
    email        VARCHAR(254),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_family_contact_channel CHECK (phone IS NOT NULL OR email IS NOT NULL),
    CONSTRAINT ck_family_contact_name CHECK (length(btrim(full_name)) > 0),
    CONSTRAINT ck_family_contact_email CHECK (email IS NULL OR (email = lower(email) AND position('@' IN email) > 1)),
    CONSTRAINT uq_family_contact_email UNIQUE (user_id, email),
    CONSTRAINT uq_family_contact_phone UNIQUE (user_id, phone)
);
CREATE INDEX ix_family_contacts_user ON family_contacts (user_id);

CREATE TABLE notification_settings (
    id                   BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    family_contact_id    BIGINT      NOT NULL REFERENCES family_contacts (id) ON DELETE CASCADE,
    channel              VARCHAR(10) NOT NULL,
    is_enabled           BOOLEAN     NOT NULL DEFAULT FALSE,
    consent_given        BOOLEAN     NOT NULL DEFAULT FALSE,
    consent_given_at     TIMESTAMPTZ,
    consent_revoked_at   TIMESTAMPTZ,
    notify_reminders     BOOLEAN     NOT NULL DEFAULT FALSE,
    notify_appointments  BOOLEAN     NOT NULL DEFAULT FALSE,
    include_details      BOOLEAN     NOT NULL DEFAULT FALSE,  -- FALSE = generic message, no titles/medical detail
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_notif_settings_contact UNIQUE (family_contact_id),   -- 1 contact : 1 settings row
    CONSTRAINT ck_notif_channel CHECK (channel IN ('EMAIL', 'SMS')),
    CONSTRAINT ck_notif_consent_time CHECK (NOT consent_given OR consent_given_at IS NOT NULL),
    CONSTRAINT ck_notif_enabled_needs_consent CHECK (NOT is_enabled OR consent_given)
);

CREATE TABLE notification_deliveries (
    id                BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    reminder_id       BIGINT       NOT NULL REFERENCES reminders (id) ON DELETE CASCADE,
    family_contact_id BIGINT       NOT NULL REFERENCES family_contacts (id) ON DELETE CASCADE,
    channel           VARCHAR(10)  NOT NULL,
    status            VARCHAR(10)  NOT NULL DEFAULT 'PENDING',
    attempt_count     INTEGER      NOT NULL DEFAULT 0,
    status_reason     VARCHAR(255),                 -- failure or skip reason
    last_attempt_at   TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_delivery_reminder_contact UNIQUE (reminder_id, family_contact_id),  -- idempotency
    CONSTRAINT ck_delivery_channel CHECK (channel IN ('EMAIL', 'SMS')),
    CONSTRAINT ck_delivery_status CHECK (status IN ('PENDING', 'SENT', 'FAILED', 'SKIPPED')),
    CONSTRAINT ck_delivery_attempts CHECK (attempt_count >= 0)
);
CREATE INDEX ix_delivery_contact ON notification_deliveries (family_contact_id);
CREATE INDEX ix_delivery_open ON notification_deliveries (status) WHERE status IN ('PENDING', 'FAILED');

-- ---------------------------------------------------------------------------
-- Preliminary AI assessment (educational, non-diagnostic)
-- ---------------------------------------------------------------------------
CREATE TABLE ai_assessments (
    id                       BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id                  BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    symptom_text             TEXT        NOT NULL,   -- sensitive: apply retention policy
    recommended_specialty_id INTEGER     REFERENCES specialties (id) ON DELETE SET NULL,
    is_emergency             BOOLEAN     NOT NULL DEFAULT FALSE,
    engine                   VARCHAR(15) NOT NULL,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_ai_engine CHECK (engine IN ('LLM', 'RULE_BASED')),
    CONSTRAINT ck_ai_symptom_text CHECK (length(btrim(symptom_text)) > 0)
);
CREATE INDEX ix_ai_assessments_user ON ai_assessments (user_id, created_at);
CREATE INDEX ix_ai_assessments_specialty ON ai_assessments (recommended_specialty_id);
