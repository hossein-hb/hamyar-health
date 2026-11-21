
ALTER TABLE doctors
ADD COLUMN verification_status VARCHAR(20) NOT NULL DEFAULT 'PENDING';

ALTER TABLE doctors
ADD CONSTRAINT ck_doctors_verification_status
CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED'));
