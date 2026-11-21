
-- Add patient consent flag for sharing AI assessment summary with doctor.
ALTER TABLE appointments
    ADD COLUMN share_summary_with_doctor BOOLEAN NOT NULL DEFAULT FALSE;
