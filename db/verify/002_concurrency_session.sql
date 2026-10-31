-- One booking attempt, kept open for 3 s so that two sessions genuinely overlap.
-- Usage: psql -v email=c.patient1@example.test -f db/verify/002_concurrency_session.sql  (hamyar_test only)
BEGIN;
INSERT INTO appointments (patient_id, doctor_id, slot_id, start_at, end_at, status)
    SELECT (SELECT id FROM users WHERE email = :'email'), s.doctor_id, s.id, s.start_at, s.end_at, 'CONFIRMED'
    FROM availability_slots s JOIN doctors d ON d.id = s.doctor_id WHERE d.license_number = 'LIC-CONC';
SELECT pg_sleep(3);
COMMIT;
