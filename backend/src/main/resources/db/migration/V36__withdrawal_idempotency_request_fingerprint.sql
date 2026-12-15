ALTER TABLE doctor_withdrawals
    ADD COLUMN request_fingerprint VARCHAR(64);

ALTER TABLE doctor_withdrawals
    ADD CONSTRAINT ck_doctor_withdrawal_request_fingerprint CHECK (
        request_fingerprint IS NULL OR request_fingerprint ~ '^[0-9a-f]{64}$'
    );
