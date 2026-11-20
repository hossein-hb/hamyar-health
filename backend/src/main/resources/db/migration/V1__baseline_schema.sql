-- Hamyar schema, Flyway baseline: the v2 DDL (20 tables) transferred verbatim from
-- db/init/001_schema.sql, the project's source of truth for DDL (docs/B1-07-ERD.md).
-- Later versions extend it (V2 = ERD v3, V3 = address/family-verification/versioning).
-- Target: PostgreSQL 16 with the btree_gist extension.

-- Hamyar - PostgreSQL schema v2 (task B1-07, extended revision)
-- v2 adds: users.national_id and security fields, doctors.clinic_address/latitude/longitude,
-- and the tables doctor_reviews, medical_documents, document_access_logs, prescriptions,
-- prescription_items, reminder_actions, virtual_sessions, audit_logs (20 tables in total).
-- Target: PostgreSQL 16 (v1 was verified on postgres:16-alpine = 16.14). Requires the btree_gist
-- extension: the EXCLUDE constraints below combine = on ids with && on time ranges.
-- Executed automatically by the official postgres image ONLY when the data
-- volume is empty (first start). See docs/B1-15-docker-setup.md.
-- NOTE: an existing v1 volume is NOT migrated by this file (users.national_id is NOT NULL).
-- The dev database holds no real data: reset it with `docker compose down -v` (dev DB only).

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
    id                    BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email                 VARCHAR(254) NOT NULL,
    password_hash         VARCHAR(255) NOT NULL,          -- BCrypt hash, never plain text
    full_name             VARCHAR(120) NOT NULL,
    national_id           VARCHAR(10)  NOT NULL,          -- 10 ASCII digits; PII: never log it, never put it in a URL
    phone                 VARCHAR(20),
    role_id               SMALLINT     NOT NULL REFERENCES roles (id) ON DELETE RESTRICT,
    is_active             BOOLEAN      NOT NULL DEFAULT TRUE,
    last_login_at         TIMESTAMPTZ,                    -- NULL = never logged in
    failed_login_attempts INTEGER      NOT NULL DEFAULT 0,
    password_changed_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT uq_users_national_id UNIQUE (national_id),
    CONSTRAINT ck_users_email_lower CHECK (email = lower(email) AND position('@' IN email) > 1),
    CONSTRAINT ck_users_full_name CHECK (length(btrim(full_name)) > 0),
    CONSTRAINT ck_users_national_id CHECK (national_id ~ '^[0-9]{10}$'),
    CONSTRAINT ck_users_failed_logins CHECK (failed_login_attempts >= 0)
);
CREATE INDEX ix_users_role_id ON users (role_id);

CREATE TABLE doctors (
    id                      BIGINT        GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id                 BIGINT        NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    specialty_id            INTEGER       NOT NULL REFERENCES specialties (id) ON DELETE RESTRICT,
    license_number          VARCHAR(50)   NOT NULL,
    bio                     TEXT,
    clinic_address          TEXT,                          -- default clinic location shown on the profile
    latitude                DECIMAL(9,6),
    longitude               DECIMAL(9,6),
    is_accepting_bookings   BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_doctors_user_id UNIQUE (user_id),          -- 1 user : 0..1 doctor profile
    CONSTRAINT uq_doctors_license UNIQUE (license_number),
    CONSTRAINT ck_doctors_clinic_address CHECK (clinic_address IS NULL OR length(btrim(clinic_address)) > 0),
    CONSTRAINT ck_doctors_latitude  CHECK (latitude  BETWEEN -90  AND 90),
    CONSTRAINT ck_doctors_longitude CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT ck_doctors_coords_pair CHECK ((latitude IS NULL) = (longitude IS NULL))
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
    -- target for the composite FKs from doctor_reviews and prescriptions (patient/doctor must match the appointment)
    CONSTRAINT uq_appt_id_patient_doctor UNIQUE (id, patient_id, doctor_id),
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
    CONSTRAINT ck_reminders_appt_link CHECK ((source = 'APPOINTMENT') = (appointment_id IS NOT NULL)),
    -- target for the composite FK from reminder_actions (the actor must be the reminder's owner)
    CONSTRAINT uq_reminders_id_user UNIQUE (id, user_id)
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

-- ===========================================================================
-- v2 extension
-- ===========================================================================

-- ---------------------------------------------------------------------------
-- Trigger functions for rules that need a lookup in another table (not expressible as CHECK).
-- They raise SQLSTATE 23000 (integrity_constraint_violation), so Spring maps them to
-- DataIntegrityViolationException like any other constraint error.
-- ---------------------------------------------------------------------------
CREATE FUNCTION fn_require_completed_appointment() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    -- FOR SHARE: the appointment cannot change status while this row is being inserted
    PERFORM 1 FROM appointments WHERE id = NEW.appointment_id AND status = 'COMPLETED' FOR SHARE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'appointment % is not COMPLETED: only completed appointments can be reviewed', NEW.appointment_id
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION fn_require_virtual_appointment() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    -- the consultation type lives on the slot (ERD decision D13)
    PERFORM 1
      FROM appointments a
      JOIN availability_slots s ON s.id = a.slot_id
     WHERE a.id = NEW.appointment_id AND s.session_type_code = 'VIRTUAL'
       FOR SHARE OF a;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'appointment % is not a VIRTUAL appointment', NEW.appointment_id
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION fn_check_document_uploader() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    -- only the patient or the doctor (user account) of the appointment may upload
    PERFORM 1
      FROM appointments a
      JOIN doctors d ON d.id = a.doctor_id
     WHERE a.id = NEW.appointment_id
       AND NEW.uploaded_by_user_id IN (a.patient_id, d.user_id);
    IF NOT FOUND THEN
        RAISE EXCEPTION 'user % is neither the patient nor the doctor of appointment %', NEW.uploaded_by_user_id, NEW.appointment_id
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END $$;

-- ---------------------------------------------------------------------------
-- Doctor reviews (rating + optional comment, moderated by an admin)
-- ---------------------------------------------------------------------------
CREATE TABLE doctor_reviews (
    id             BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    doctor_id      BIGINT      NOT NULL,
    patient_id     BIGINT      NOT NULL,
    appointment_id BIGINT      NOT NULL,
    rating         SMALLINT    NOT NULL,
    comment        TEXT,
    is_approved    BOOLEAN     NOT NULL DEFAULT FALSE,
    approved_by    BIGINT      REFERENCES users (id) ON DELETE RESTRICT,   -- admin who approved (role checked in Spring Boot)
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- patient and doctor must be those of the appointment (carries the relationships to users and doctors)
    CONSTRAINT fk_reviews_appointment FOREIGN KEY (appointment_id, patient_id, doctor_id)
        REFERENCES appointments (id, patient_id, doctor_id) ON DELETE RESTRICT,
    -- one review per patient per doctor per appointment (anti-spam); also serves as FK index
    CONSTRAINT uq_reviews_appt_patient_doctor UNIQUE (appointment_id, patient_id, doctor_id),
    CONSTRAINT ck_reviews_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT ck_reviews_comment CHECK (comment IS NULL OR (length(btrim(comment)) > 0 AND length(comment) <= 2000)),
    CONSTRAINT ck_reviews_approval CHECK (is_approved = (approved_by IS NOT NULL))
);
CREATE INDEX ix_reviews_doctor_approved ON doctor_reviews (doctor_id, created_at) WHERE is_approved;
CREATE INDEX ix_reviews_pending ON doctor_reviews (created_at) WHERE NOT is_approved;
CREATE INDEX ix_reviews_patient ON doctor_reviews (patient_id);
CREATE INDEX ix_reviews_approved_by ON doctor_reviews (approved_by) WHERE approved_by IS NOT NULL;

CREATE TRIGGER tr_reviews_require_completed
    BEFORE INSERT OR UPDATE OF appointment_id ON doctor_reviews
    FOR EACH ROW EXECUTE FUNCTION fn_require_completed_appointment();

-- ---------------------------------------------------------------------------
-- Medical documents (virtual visits) and their access log
-- ---------------------------------------------------------------------------
CREATE TABLE medical_documents (
    id                  BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    appointment_id      BIGINT       NOT NULL REFERENCES appointments (id) ON DELETE RESTRICT,
    uploaded_by_user_id BIGINT       NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    file_name           VARCHAR(255) NOT NULL,   -- display name only, never used as a path
    storage_key         VARCHAR(500) NOT NULL,   -- opaque server-generated key in private storage, never a public URL
    mime_type           VARCHAR(100) NOT NULL,
    file_size           INTEGER      NOT NULL,   -- bytes
    uploaded_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_meddocs_storage_key UNIQUE (storage_key),
    CONSTRAINT ck_meddocs_file_name CHECK (length(btrim(file_name)) > 0 AND file_name !~ '[/\\]'),
    CONSTRAINT ck_meddocs_storage_key CHECK (storage_key ~ '^[A-Za-z0-9][A-Za-z0-9/_.-]*$' AND storage_key !~ '\.\.'),
    CONSTRAINT ck_meddocs_mime CHECK (mime_type IN ('application/pdf', 'image/jpeg', 'image/png')),
    CONSTRAINT ck_meddocs_size CHECK (file_size > 0 AND file_size <= 10485760)   -- 10 MiB (provisional limit)
);
CREATE INDEX ix_meddocs_appointment ON medical_documents (appointment_id, uploaded_at);
CREATE INDEX ix_meddocs_uploader ON medical_documents (uploaded_by_user_id);

CREATE TRIGGER tr_meddocs_require_virtual
    BEFORE INSERT OR UPDATE OF appointment_id ON medical_documents
    FOR EACH ROW EXECUTE FUNCTION fn_require_virtual_appointment();
CREATE TRIGGER tr_meddocs_check_uploader
    BEFORE INSERT OR UPDATE OF appointment_id, uploaded_by_user_id ON medical_documents
    FOR EACH ROW EXECUTE FUNCTION fn_check_document_uploader();

CREATE TABLE document_access_logs (
    id          BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id BIGINT      NOT NULL REFERENCES medical_documents (id) ON DELETE RESTRICT,
    accessed_by BIGINT      NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    action      VARCHAR(10) NOT NULL,
    accessed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_doc_access_action CHECK (action IN ('VIEW', 'DOWNLOAD'))
);
CREATE INDEX ix_doc_access_document ON document_access_logs (document_id, accessed_at);
CREATE INDEX ix_doc_access_user ON document_access_logs (accessed_by, accessed_at);

-- ---------------------------------------------------------------------------
-- Prescriptions (header + lines). Free text only; no drug catalogue.
-- ---------------------------------------------------------------------------
CREATE TABLE prescriptions (
    id             BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    appointment_id BIGINT      NOT NULL,
    doctor_id      BIGINT      NOT NULL,
    patient_id     BIGINT      NOT NULL,
    notes          TEXT,
    status         VARCHAR(10) NOT NULL DEFAULT 'DRAFT',
    issued_at      TIMESTAMPTZ,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- doctor and patient must be those of the appointment (carries the relationships to users and doctors)
    CONSTRAINT fk_presc_appointment FOREIGN KEY (appointment_id, patient_id, doctor_id)
        REFERENCES appointments (id, patient_id, doctor_id) ON DELETE RESTRICT,
    CONSTRAINT ck_presc_status CHECK (status IN ('DRAFT', 'ISSUED', 'CANCELLED')),
    CONSTRAINT ck_presc_issued_at CHECK (
        (status = 'DRAFT'  AND issued_at IS NULL)
        OR (status = 'ISSUED' AND issued_at IS NOT NULL)
        OR status = 'CANCELLED'                 -- cancelled either as a draft or after issue
    ),
    CONSTRAINT ck_presc_notes CHECK (notes IS NULL OR length(btrim(notes)) > 0)
);
CREATE INDEX ix_presc_appointment ON prescriptions (appointment_id);
CREATE INDEX ix_presc_patient ON prescriptions (patient_id, created_at);
CREATE INDEX ix_presc_doctor ON prescriptions (doctor_id, created_at);

CREATE TABLE prescription_items (
    id              BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    prescription_id BIGINT       NOT NULL REFERENCES prescriptions (id) ON DELETE RESTRICT,
    medication_name VARCHAR(150) NOT NULL,
    dosage          VARCHAR(100) NOT NULL,
    frequency       VARCHAR(100) NOT NULL,
    duration        VARCHAR(100),
    instructions    TEXT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_pitems_medication CHECK (length(btrim(medication_name)) > 0),
    CONSTRAINT ck_pitems_dosage CHECK (length(btrim(dosage)) > 0),
    CONSTRAINT ck_pitems_frequency CHECK (length(btrim(frequency)) > 0)
);
CREATE INDEX ix_pitems_prescription ON prescription_items (prescription_id);

-- ---------------------------------------------------------------------------
-- Reminder actions (DONE / SNOOZE / DISMISS history)
-- ---------------------------------------------------------------------------
CREATE TABLE reminder_actions (
    id          BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    reminder_id BIGINT      NOT NULL,
    user_id     BIGINT      NOT NULL,
    action      VARCHAR(10) NOT NULL,
    acted_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- the actor must be the owner of the reminder (carries the relationship to users)
    CONSTRAINT fk_ractions_reminder FOREIGN KEY (reminder_id, user_id)
        REFERENCES reminders (id, user_id) ON DELETE CASCADE,
    CONSTRAINT ck_ractions_action CHECK (action IN ('DONE', 'SNOOZE', 'DISMISS'))
);
CREATE INDEX ix_ractions_reminder ON reminder_actions (reminder_id, acted_at);
CREATE INDEX ix_ractions_user ON reminder_actions (user_id, acted_at);

-- ---------------------------------------------------------------------------
-- Virtual sessions (one per VIRTUAL appointment; the meeting URL stays on the slot)
-- ---------------------------------------------------------------------------
CREATE TABLE virtual_sessions (
    id             BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    appointment_id BIGINT       NOT NULL REFERENCES appointments (id) ON DELETE RESTRICT,
    started_at     TIMESTAMPTZ,
    ended_at       TIMESTAMPTZ,
    recording_url  VARCHAR(500),               -- reserved: recording needs a consent flow that does not exist yet; keep NULL
    status         VARCHAR(12)  NOT NULL DEFAULT 'SCHEDULED',
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_vsessions_appointment UNIQUE (appointment_id),         -- 1 appointment : 0..1 session
    CONSTRAINT ck_vsessions_status CHECK (status IN ('SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_vsessions_times CHECK (
        (status IN ('SCHEDULED', 'CANCELLED') AND started_at IS NULL AND ended_at IS NULL)
        OR (status = 'IN_PROGRESS' AND started_at IS NOT NULL AND ended_at IS NULL)
        OR (status = 'COMPLETED' AND started_at IS NOT NULL AND ended_at IS NOT NULL AND ended_at > started_at)
    ),
    CONSTRAINT ck_vsessions_recording_url CHECK (recording_url IS NULL OR recording_url ~ '^https://[^[:space:]]+$'),
    CONSTRAINT ck_vsessions_recording_started CHECK (recording_url IS NULL OR started_at IS NOT NULL)
);
CREATE INDEX ix_vsessions_open ON virtual_sessions (status) WHERE status IN ('SCHEDULED', 'IN_PROGRESS');

CREATE TRIGGER tr_vsessions_require_virtual
    BEFORE INSERT OR UPDATE OF appointment_id ON virtual_sessions
    FOR EACH ROW EXECUTE FUNCTION fn_require_virtual_appointment();

-- ---------------------------------------------------------------------------
-- Audit log (written by triggers on the sensitive tables; sensitive itself: admin-only, apply retention)
-- ---------------------------------------------------------------------------
CREATE TABLE audit_logs (
    id         BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    table_name VARCHAR(40) NOT NULL,
    record_id  BIGINT      NOT NULL,
    action     VARCHAR(10) NOT NULL,
    changed_by BIGINT      REFERENCES users (id) ON DELETE RESTRICT,   -- NULL = system / unknown actor
    changed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    old_data   JSONB,
    new_data   JSONB,
    CONSTRAINT ck_audit_table CHECK (table_name IN ('appointments', 'prescriptions', 'prescription_items', 'medical_documents')),
    CONSTRAINT ck_audit_action CHECK (action IN ('INSERT', 'UPDATE', 'DELETE')),
    CONSTRAINT ck_audit_payload CHECK (
        (action = 'INSERT' AND old_data IS NULL     AND new_data IS NOT NULL)
        OR (action = 'UPDATE' AND old_data IS NOT NULL AND new_data IS NOT NULL)
        OR (action = 'DELETE' AND old_data IS NOT NULL AND new_data IS NULL)
    )
);
CREATE INDEX ix_audit_record ON audit_logs (table_name, record_id, changed_at);
CREATE INDEX ix_audit_changed_by ON audit_logs (changed_by) WHERE changed_by IS NOT NULL;
CREATE INDEX ix_audit_changed_at ON audit_logs (changed_at);

-- The actor comes from the transaction-local setting hamyar.user_id, which the backend sets per
-- transaction:  SELECT set_config('hamyar.user_id', '<users.id>', true);
-- If it is not set, changed_by stays NULL.
CREATE FUNCTION fn_audit_row() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    v_actor BIGINT := NULLIF(current_setting('hamyar.user_id', true), '')::bigint;
    v_old   JSONB;
    v_new   JSONB;
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN v_old := to_jsonb(OLD); END IF;
    IF TG_OP IN ('INSERT', 'UPDATE') THEN v_new := to_jsonb(NEW); END IF;
    IF TG_OP = 'UPDATE' AND v_old = v_new THEN
        RETURN NULL;                              -- no-op update: nothing to record
    END IF;
    INSERT INTO audit_logs (table_name, record_id, action, changed_by, old_data, new_data)
    VALUES (TG_TABLE_NAME, (COALESCE(v_new, v_old) ->> 'id')::bigint, TG_OP, v_actor, v_old, v_new);
    RETURN NULL;
END $$;

CREATE TRIGGER tr_audit_appointments
    AFTER INSERT OR UPDATE OR DELETE ON appointments
    FOR EACH ROW EXECUTE FUNCTION fn_audit_row();
CREATE TRIGGER tr_audit_prescriptions
    AFTER INSERT OR UPDATE OR DELETE ON prescriptions
    FOR EACH ROW EXECUTE FUNCTION fn_audit_row();
CREATE TRIGGER tr_audit_prescription_items
    AFTER INSERT OR UPDATE OR DELETE ON prescription_items
    FOR EACH ROW EXECUTE FUNCTION fn_audit_row();
CREATE TRIGGER tr_audit_medical_documents
    AFTER INSERT OR UPDATE OR DELETE ON medical_documents
    FOR EACH ROW EXECUTE FUNCTION fn_audit_row();
