-- ERD schema v3 (docs/B1-07-ERD.md §11): the four tables and eleven columns the API contract
-- needs on top of the v2 baseline. Deviations from the document are noted inline; every enum here
-- is the domain the JPA entities already use (e.g. reminders.source = USER, not MANUAL).

-- ---------------------------------------------------------------------------
-- users: login lock end and optional birth date (D16)
-- ---------------------------------------------------------------------------
ALTER TABLE users ADD COLUMN locked_until TIMESTAMPTZ;
ALTER TABLE users ADD COLUMN birth_date DATE;

-- ---------------------------------------------------------------------------
-- doctors: admin verification (D31)
-- ---------------------------------------------------------------------------
ALTER TABLE doctors
    ADD COLUMN verification_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN verified_at TIMESTAMPTZ,
    ADD COLUMN rejection_reason VARCHAR(500);
ALTER TABLE doctors ADD CONSTRAINT ck_doctors_verification CHECK (
    verification_status IN ('PENDING', 'VERIFIED', 'REJECTED')
    AND (verification_status <> 'VERIFIED' OR verified_at IS NOT NULL)
    AND (verification_status <> 'REJECTED' OR rejection_reason IS NOT NULL)
);

-- ---------------------------------------------------------------------------
-- session_types: BOTH is a slot type (D26). An appointment is never BOTH.
-- ---------------------------------------------------------------------------
ALTER TABLE session_types DROP CONSTRAINT ck_session_types_code;
ALTER TABLE session_types ADD CONSTRAINT ck_session_types_code
    CHECK (code IN ('IN_PERSON', 'VIRTUAL', 'BOTH'));

-- A BOTH slot must carry both delivery details so either concrete type can be served (D26).
ALTER TABLE availability_slots DROP CONSTRAINT ck_slots_type_details;
ALTER TABLE availability_slots ADD CONSTRAINT ck_slots_type_details CHECK (
    (session_type_code = 'IN_PERSON'
        AND location_address IS NOT NULL AND length(btrim(location_address)) > 0
        AND meeting_url IS NULL)
    OR
    (session_type_code = 'VIRTUAL'
        AND meeting_url IS NOT NULL AND meeting_url ~ '^https://[^[:space:]]+$'
        AND location_address IS NULL)
    OR
    (session_type_code = 'BOTH'
        AND location_address IS NOT NULL AND length(btrim(location_address)) > 0
        AND meeting_url IS NOT NULL AND meeting_url ~ '^https://[^[:space:]]+$')
);

-- ---------------------------------------------------------------------------
-- appointments: the concrete consultation type of one visit (D26, D33)
-- ---------------------------------------------------------------------------
ALTER TABLE appointments
    ADD COLUMN session_type_code VARCHAR(10),
    ADD COLUMN assessment_id BIGINT,
    ADD COLUMN share_summary_with_doctor BOOLEAN NOT NULL DEFAULT FALSE;
-- The table is created empty by V1, so the NOT NULL can be applied immediately.
ALTER TABLE appointments ALTER COLUMN session_type_code SET NOT NULL;
ALTER TABLE appointments ADD CONSTRAINT ck_appt_session_type
    CHECK (session_type_code IN ('IN_PERSON', 'VIRTUAL'));
ALTER TABLE appointments ADD CONSTRAINT fk_appt_assessment
    FOREIGN KEY (assessment_id) REFERENCES ai_assessments (id) ON DELETE SET NULL;
CREATE INDEX ix_appt_assessment ON appointments (assessment_id) WHERE assessment_id IS NOT NULL;

-- ---------------------------------------------------------------------------
-- reminders: category and repeat rule (D32)
-- ---------------------------------------------------------------------------
ALTER TABLE reminders
    ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'OTHER',
    ADD COLUMN repeat_rule VARCHAR(10);
ALTER TABLE reminders ADD CONSTRAINT ck_reminders_type
    CHECK (type IN ('MEDICATION', 'APPOINTMENT', 'DAILY', 'OTHER'));
ALTER TABLE reminders ADD CONSTRAINT ck_reminders_repeat
    CHECK (repeat_rule IS NULL OR repeat_rule IN ('DAILY', 'WEEKLY', 'MONTHLY'));
ALTER TABLE reminders ADD CONSTRAINT ck_reminders_appt_no_repeat
    CHECK (appointment_id IS NULL OR repeat_rule IS NULL);

-- The v2 baseline used MANUAL; the application domain is USER, so align the column with it.
ALTER TABLE reminders DROP CONSTRAINT ck_reminders_source;
ALTER TABLE reminders ALTER COLUMN source SET DEFAULT 'USER';
ALTER TABLE reminders ADD CONSTRAINT ck_reminders_source
    CHECK (source IN ('USER', 'AI_PARSED', 'APPOINTMENT'));

-- ---------------------------------------------------------------------------
-- ai_assessments: optional usefulness feedback (D33)
-- ---------------------------------------------------------------------------
ALTER TABLE ai_assessments ADD COLUMN usefulness_rating SMALLINT;
ALTER TABLE ai_assessments ADD CONSTRAINT ck_assessment_rating
    CHECK (usefulness_rating IS NULL OR usefulness_rating BETWEEN 1 AND 5);

-- ---------------------------------------------------------------------------
-- user_preferences (1:1, D28)
-- ---------------------------------------------------------------------------
CREATE TABLE user_preferences (
    id            BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id       BIGINT      NOT NULL,
    font_size     VARCHAR(10) NOT NULL DEFAULT 'MEDIUM',
    simple_mode   BOOLEAN     NOT NULL DEFAULT FALSE,
    voice_enabled BOOLEAN     NOT NULL DEFAULT TRUE,
    high_contrast BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_prefs_user UNIQUE (user_id),
    CONSTRAINT fk_prefs_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_prefs_font_size CHECK (font_size IN ('SMALL', 'MEDIUM', 'LARGE'))
);

-- ---------------------------------------------------------------------------
-- notifications: in-app feed of a user (D29)
-- ---------------------------------------------------------------------------
CREATE TABLE notifications (
    id          BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    type        VARCHAR(30)  NOT NULL,
    title       VARCHAR(200) NOT NULL,
    body        VARCHAR(1000) NOT NULL,
    entity_type VARCHAR(30),
    entity_id   BIGINT,
    is_read     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_notifications_type CHECK (type IN ('REMINDER_DUE', 'APPOINTMENT_BOOKED',
        'APPOINTMENT_RESCHEDULED', 'APPOINTMENT_CANCELLED', 'APPOINTMENT_COMPLETED',
        'FAMILY_NOTIFICATION_SENT', 'DOCTOR_VERIFIED', 'DOCTOR_REJECTED', 'TEST')),
    CONSTRAINT ck_notifications_entity_type CHECK (entity_type IS NULL
        OR entity_type IN ('REMINDER', 'APPOINTMENT', 'DOCTOR')),
    CONSTRAINT ck_notifications_title CHECK (length(btrim(title)) > 0)
);
CREATE INDEX ix_notifications_user_created ON notifications (user_id, created_at DESC);
CREATE INDEX ix_notifications_user_unread ON notifications (user_id, created_at DESC) WHERE NOT is_read;

-- ---------------------------------------------------------------------------
-- booking_proposals: confirmable voice/text proposals (D27)
-- ---------------------------------------------------------------------------
CREATE TABLE booking_proposals (
    id                BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id           BIGINT      NOT NULL,
    assessment_id     BIGINT,
    specialty_id      INTEGER,
    doctor_id         BIGINT,
    slot_id           BIGINT,
    session_type_code VARCHAR(10),
    appointment_id    BIGINT,
    original_request  TEXT,
    status            VARCHAR(10) NOT NULL DEFAULT 'DRAFT',
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_proposals_status CHECK (status IN ('DRAFT', 'CONFIRMED', 'REJECTED', 'EXPIRED')),
    CONSTRAINT ck_proposals_confirmed CHECK (status <> 'CONFIRMED'
        OR (appointment_id IS NOT NULL AND doctor_id IS NOT NULL AND slot_id IS NOT NULL
            AND session_type_code IS NOT NULL)),
    CONSTRAINT fk_proposals_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_proposals_assessment FOREIGN KEY (assessment_id)
        REFERENCES ai_assessments (id) ON DELETE SET NULL,
    CONSTRAINT fk_proposals_specialty FOREIGN KEY (specialty_id)
        REFERENCES specialties (id) ON DELETE SET NULL,
    CONSTRAINT fk_proposals_doctor FOREIGN KEY (doctor_id) REFERENCES doctors (id) ON DELETE SET NULL,
    CONSTRAINT fk_proposals_slot FOREIGN KEY (slot_id)
        REFERENCES availability_slots (id) ON DELETE SET NULL,
    CONSTRAINT fk_proposals_session_type FOREIGN KEY (session_type_code)
        REFERENCES session_types (code) ON DELETE SET NULL,
    CONSTRAINT fk_proposals_appointment FOREIGN KEY (appointment_id)
        REFERENCES appointments (id) ON DELETE RESTRICT
);
CREATE INDEX ix_proposals_user_status ON booking_proposals (user_id, status);
CREATE INDEX ix_proposals_doctor ON booking_proposals (doctor_id) WHERE doctor_id IS NOT NULL;

-- ---------------------------------------------------------------------------
-- refresh_tokens: server-side revocation of long-lived tokens (D30)
-- ---------------------------------------------------------------------------
CREATE TABLE refresh_tokens (
    id         BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_rt_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_rt_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX ix_rt_user ON refresh_tokens (user_id);
CREATE INDEX ix_rt_active ON refresh_tokens (expires_at) WHERE revoked_at IS NULL;

-- ---------------------------------------------------------------------------
-- Ninth trigger: the appointment type must be compatible with its slot (D26)
-- ---------------------------------------------------------------------------
CREATE FUNCTION fn_appt_slot_type_match() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    v_slot_type VARCHAR(20);
BEGIN
    SELECT s.session_type_code INTO v_slot_type FROM availability_slots s WHERE s.id = NEW.slot_id;
    IF v_slot_type = 'BOTH' THEN
        IF NEW.session_type_code NOT IN ('IN_PERSON', 'VIRTUAL') THEN
            RAISE EXCEPTION 'appointment session_type_code must be IN_PERSON or VIRTUAL'
                USING ERRCODE = 'integrity_constraint_violation';
        END IF;
    ELSIF v_slot_type IS DISTINCT FROM NEW.session_type_code THEN
        RAISE EXCEPTION 'appointment type % does not match slot type %',
            NEW.session_type_code, v_slot_type USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER tr_appt_slot_type_match
    BEFORE INSERT OR UPDATE OF slot_id, session_type_code ON appointments
    FOR EACH ROW EXECUTE FUNCTION fn_appt_slot_type_match();

-- The two v2 trigger functions derived the type through a join on the slot; the appointment now
-- stores its concrete type, so read it directly (fewer joins on a hot path).
CREATE OR REPLACE FUNCTION fn_require_virtual_appointment() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    PERFORM 1 FROM appointments WHERE id = NEW.appointment_id AND session_type_code = 'VIRTUAL'
        FOR SHARE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'appointment % is not a VIRTUAL appointment', NEW.appointment_id
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END $$;
