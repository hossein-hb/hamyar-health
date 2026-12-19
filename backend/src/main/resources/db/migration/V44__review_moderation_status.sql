-- Review moderation needs an explicit PENDING / APPROVED / REJECTED status and a moderation
-- timestamp. The old boolean is_approved becomes the APPROVED branch of moderation_status.

ALTER TABLE doctor_reviews
    ADD COLUMN moderation_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN moderated_at TIMESTAMPTZ;

UPDATE doctor_reviews
   SET moderation_status = 'APPROVED',
       moderated_at = updated_at
 WHERE is_approved = TRUE;

ALTER TABLE doctor_reviews DROP CONSTRAINT ck_reviews_approval;
DROP INDEX ix_reviews_doctor_approved;
DROP INDEX ix_reviews_pending;
ALTER TABLE doctor_reviews DROP COLUMN is_approved;

ALTER TABLE doctor_reviews ADD CONSTRAINT ck_reviews_moderation_status
    CHECK (moderation_status IN ('PENDING', 'APPROVED', 'REJECTED'));
ALTER TABLE doctor_reviews ADD CONSTRAINT ck_reviews_moderation CHECK (
    (moderation_status = 'PENDING') = (approved_by IS NULL)
    AND (moderation_status = 'PENDING') = (moderated_at IS NULL)
);

CREATE INDEX ix_reviews_doctor_approved
    ON doctor_reviews (doctor_id, created_at) WHERE moderation_status = 'APPROVED';
CREATE INDEX ix_reviews_pending
    ON doctor_reviews (created_at) WHERE moderation_status = 'PENDING';
CREATE INDEX ix_reviews_moderation_status
    ON doctor_reviews (moderation_status);
