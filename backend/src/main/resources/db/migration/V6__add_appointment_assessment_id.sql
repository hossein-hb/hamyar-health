ALTER TABLE appointments
    ADD COLUMN assessment_id BIGINT;

ALTER TABLE appointments
    ADD CONSTRAINT fk_appointments_assessment
    FOREIGN KEY (assessment_id)
    REFERENCES ai_assessments (id)
    ON DELETE SET NULL;

CREATE INDEX ix_appointments_assessment
    ON appointments (assessment_id);
