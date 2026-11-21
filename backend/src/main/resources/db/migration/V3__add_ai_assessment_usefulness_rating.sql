-- Add optional user feedback rating to AI assessments.
ALTER TABLE ai_assessments
    ADD COLUMN usefulness_rating SMALLINT;

ALTER TABLE ai_assessments
    ADD CONSTRAINT ck_ai_usefulness_rating
    CHECK (
        usefulness_rating IS NULL
        OR usefulness_rating BETWEEN 1 AND 5
    );
