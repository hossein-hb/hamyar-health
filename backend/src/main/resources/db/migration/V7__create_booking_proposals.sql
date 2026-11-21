CREATE TABLE booking_proposals (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    user_id BIGINT NOT NULL,
    assessment_id BIGINT,
    specialty_id INTEGER,
    doctor_id BIGINT,
    slot_id BIGINT,
    session_type_code VARCHAR(10),
    appointment_id BIGINT,

    original_request TEXT,

    status VARCHAR(10) NOT NULL DEFAULT 'DRAFT',

    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_booking_proposals_user
        FOREIGN KEY (user_id)
        REFERENCES users (id)
        ON DELETE CASCADE,

    CONSTRAINT fk_booking_proposals_assessment
        FOREIGN KEY (assessment_id)
        REFERENCES ai_assessments (id)
        ON DELETE SET NULL,

    CONSTRAINT fk_booking_proposals_specialty
        FOREIGN KEY (specialty_id)
        REFERENCES specialties (id)
        ON DELETE SET NULL,

    CONSTRAINT fk_booking_proposals_doctor
        FOREIGN KEY (doctor_id)
        REFERENCES doctors (id)
        ON DELETE SET NULL,

    CONSTRAINT fk_booking_proposals_slot
        FOREIGN KEY (slot_id)
        REFERENCES availability_slots (id)
        ON DELETE SET NULL,

    CONSTRAINT fk_booking_proposals_appointment
        FOREIGN KEY (appointment_id)
        REFERENCES appointments (id)
        ON DELETE RESTRICT,

    CONSTRAINT ck_booking_proposals_session_type
        CHECK (
            session_type_code IS NULL
            OR session_type_code IN ('IN_PERSON', 'VIRTUAL')
        ),

    CONSTRAINT ck_booking_proposals_status
        CHECK (status IN ('DRAFT', 'CONFIRMED', 'REJECTED', 'EXPIRED'))
);
