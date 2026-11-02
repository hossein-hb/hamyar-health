-- Constraint self-test for the Hamyar schema v2 (B1-07 / B1-16 DB-001..DB-099).
-- Everything runs inside one transaction that is ROLLED BACK: no data persists.
-- Run:  docker compose exec -T postgres psql -U hamyar_user -d hamyar -v ON_ERROR_STOP=1 < db/verify/001_constraints_check.sql
-- Any failed expectation aborts the script with 'FAIL: ...'. Expected: 99 'PASS: DB-0xx' notices.
-- Uses synthetic data only (national IDs are format-valid fakes, not real people).
-- Safe against the dev DB (rollback), but prefer a fresh/disposable DB (hamyar_test).

BEGIN;

CREATE FUNCTION pg_temp.expect_error(stmt text, expected text, label text) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    BEGIN
        EXECUTE stmt;
    EXCEPTION WHEN OTHERS THEN
        IF SQLSTATE = ANY (string_to_array(expected, ',')) THEN
            RAISE NOTICE 'PASS: % (SQLSTATE %)', label, SQLSTATE;
            RETURN;
        END IF;
        RAISE EXCEPTION 'FAIL: % (expected %, got % - %)', label, expected, SQLSTATE, SQLERRM;
    END;
    RAISE EXCEPTION 'FAIL: % (statement succeeded but should have failed)', label;
END $$;

DO $$
DECLARE
    p1 bigint; p2 bigint; u_d1 bigint; u_d2 bigint; adm bigint;
    d1 bigint; d2 bigint; sp int;
    s1 bigint; s2 bigint; s3 bigint; s4 bigint; s5 bigint; s6 bigint;
    a1 bigint; fc bigint; rem bigint; rem2 bigint;
    a_v bigint; a_ip bigint; a_v2 bigint;
    rv bigint; doc1 bigint; doc2 bigint; pr bigint; pit bigint; vs bigint;
    n1 bigint; n2 bigint; r record;
BEGIN
    INSERT INTO users (email, password_hash, full_name, national_id, role_id) VALUES ('patient1@example.test', 'x', 'Test Patient 1', '1000000001', 1) RETURNING id INTO p1;
    INSERT INTO users (email, password_hash, full_name, national_id, role_id) VALUES ('patient2@example.test', 'x', 'Test Patient 2', '1000000002', 2) RETURNING id INTO p2;
    INSERT INTO users (email, password_hash, full_name, national_id, role_id) VALUES ('doctor1@example.test',  'x', 'Test Doctor 1',  '2000000001', 3) RETURNING id INTO u_d1;
    INSERT INTO users (email, password_hash, full_name, national_id, role_id) VALUES ('doctor2@example.test',  'x', 'Test Doctor 2',  '2000000002', 3) RETURNING id INTO u_d2;
    INSERT INTO users (email, password_hash, full_name, national_id, role_id) VALUES ('admin@example.test',    'x', 'Test Admin',     '3000000001', 4) RETURNING id INTO adm;
    SELECT id INTO sp FROM specialties WHERE name = 'Cardiology';
    INSERT INTO doctors (user_id, specialty_id, license_number) VALUES (u_d1, sp, 'LIC-T1') RETURNING id INTO d1;
    INSERT INTO doctors (user_id, specialty_id, license_number) VALUES (u_d2, sp, 'LIC-T2') RETURNING id INTO d2;

    -- USERS / DOCTORS
    PERFORM pg_temp.expect_error($q$INSERT INTO users (email,password_hash,full_name,national_id,role_id) VALUES ('patient1@example.test','x','Dup','9000000001',1)$q$, '23505', 'DB-001 duplicate email rejected');
    PERFORM pg_temp.expect_error($q$INSERT INTO users (email,password_hash,full_name,national_id,role_id) VALUES ('UPPER@example.test','x','Upper','9000000002',1)$q$, '23514', 'DB-002 non-lowercase email rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO doctors (user_id,specialty_id,license_number) VALUES (%s,%s,'LIC-T9')$q$, u_d1, sp), '23505', 'DB-003 second doctor profile for same user rejected');

    -- AVAILABILITY
    INSERT INTO availability_slots (doctor_id, start_at, end_at, session_type_code, meeting_url)
        VALUES (d1, '2030-01-01 09:00+00', '2030-01-01 09:30+00', 'VIRTUAL', 'https://meet.jit.si/hamyar-test-room-1') RETURNING id INTO s1;
    INSERT INTO availability_slots (doctor_id, start_at, end_at, session_type_code, location_address)
        VALUES (d1, '2030-01-01 09:30+00', '2030-01-01 10:00+00', 'IN_PERSON', 'Test Clinic, Room 5') RETURNING id INTO s2;
    INSERT INTO availability_slots (doctor_id, start_at, end_at, session_type_code, location_address)
        VALUES (d2, '2030-01-01 09:00+00', '2030-01-01 09:30+00', 'IN_PERSON', 'Test Clinic, Room 7') RETURNING id INTO s3;
    RAISE NOTICE 'PASS: DB-004 back-to-back slots for the same doctor allowed';

    PERFORM pg_temp.expect_error(format($q$INSERT INTO availability_slots (doctor_id,start_at,end_at,session_type_code,location_address) VALUES (%s,'2030-01-01 09:15+00','2030-01-01 09:45+00','IN_PERSON','X')$q$, d1), '23P01', 'DB-005 overlapping open slot for same doctor rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO availability_slots (doctor_id,start_at,end_at,session_type_code,location_address) VALUES (%s,'2030-01-02 10:00+00','2030-01-02 09:00+00','IN_PERSON','X')$q$, d1), '23514', 'DB-006 end before start rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO availability_slots (doctor_id,start_at,end_at,session_type_code) VALUES (%s,'2030-01-03 09:00+00','2030-01-03 09:30+00','VIRTUAL')$q$, d1), '23514', 'DB-007 VIRTUAL slot without meeting URL rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO availability_slots (doctor_id,start_at,end_at,session_type_code) VALUES (%s,'2030-01-03 09:00+00','2030-01-03 09:30+00','IN_PERSON')$q$, d1), '23514', 'DB-008 IN_PERSON slot without address rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO availability_slots (doctor_id,start_at,end_at,session_type_code,location_address,meeting_url) VALUES (%s,'2030-01-03 09:00+00','2030-01-03 09:30+00','IN_PERSON','X','https://a.example')$q$, d1), '23514', 'DB-009 IN_PERSON slot with meeting URL rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO availability_slots (doctor_id,start_at,end_at,session_type_code,meeting_url) VALUES (%s,'2030-01-03 09:00+00','2030-01-03 09:30+00','VIRTUAL','http://insecure.example')$q$, d1), '23514', 'DB-010 non-https meeting URL rejected');

    -- APPOINTMENTS
    INSERT INTO appointments (patient_id, doctor_id, slot_id, start_at, end_at, status)
        VALUES (p1, d1, s1, '2030-01-01 09:00+00', '2030-01-01 09:30+00', 'CONFIRMED') RETURNING id INTO a1;
    RAISE NOTICE 'PASS: DB-011 valid booking accepted';

    PERFORM pg_temp.expect_error(format($q$INSERT INTO appointments (patient_id,doctor_id,slot_id,start_at,end_at,status) VALUES (%s,%s,%s,'2030-01-01 09:00+00','2030-01-01 09:30+00','PENDING')$q$, p2, d1, s1), '23505,23P01', 'DB-012 second active booking of same slot rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO appointments (patient_id,doctor_id,slot_id,start_at,end_at,status) VALUES (%s,%s,%s,'2030-01-01 09:00+00','2030-01-01 09:30+00','PENDING')$q$, p1, d2, s3), '23P01', 'DB-013 patient double-booked across doctors rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO appointments (patient_id,doctor_id,slot_id,start_at,end_at,status) VALUES (%s,%s,%s,'2030-01-01 09:35+00','2030-01-01 10:00+00','PENDING')$q$, p2, d1, s2), '23503', 'DB-014 appointment time differing from slot rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO appointments (patient_id,doctor_id,slot_id,start_at,end_at,status) VALUES (%s,%s,%s,'2030-01-01 09:30+00','2030-01-01 10:00+00','PENDING')$q$, p2, d2, s2), '23503', 'DB-015 appointment with wrong doctor for slot rejected');
    PERFORM pg_temp.expect_error(format($q$UPDATE appointments SET status='CANCELLED' WHERE id=%s$q$, a1), '23514', 'DB-016 CANCELLED without cancelled_at rejected');

    UPDATE appointments SET status = 'CANCELLED', cancelled_at = now(), cancelled_by_user_id = p1, cancellation_reason = 'test' WHERE id = a1;
    INSERT INTO appointments (patient_id, doctor_id, slot_id, start_at, end_at, status)
        VALUES (p2, d1, s1, '2030-01-01 09:00+00', '2030-01-01 09:30+00', 'PENDING');
    RAISE NOTICE 'PASS: DB-017 slot bookable again after cancellation';

    -- REMINDERS
    PERFORM pg_temp.expect_error(format($q$INSERT INTO reminders (user_id,title,remind_at,status,source) VALUES (%s,'x','2030-01-01 08:00+00','DRAFT','MANUAL')$q$, p1), '23514', 'DB-018 DRAFT with MANUAL source rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO reminders (user_id,title,remind_at,status) VALUES (%s,'Take pill','2030-01-01 08:00+00','CONFIRMED')$q$, p1), '23514', 'DB-019 CONFIRMED without confirmed_at rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO reminders (user_id,title,remind_at,status,confirmed_at) VALUES (%s,'   ','2030-01-01 08:00+00','CONFIRMED',now())$q$, p1), '23514', 'DB-020 blank title rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO reminders (user_id,title,status,confirmed_at) VALUES (%s,'No time','CONFIRMED',now())$q$, p1), '23514', 'DB-021 confirmed reminder without remind_at rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO reminders (user_id,title,remind_at,status,source,confirmed_at) VALUES (%s,'Appt','2030-01-01 08:00+00','CONFIRMED','APPOINTMENT',now())$q$, p1), '23514', 'DB-022 APPOINTMENT reminder without appointment_id rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO reminders (user_id,title,status,source) VALUES (%s,'Draft','DRAFT','AI_PARSED')$q$, p1), '23514', 'DB-023 AI draft without original_text rejected');
    INSERT INTO reminders (user_id, title, status, source, original_text)
        VALUES (p1, 'Take blood pressure pill', 'DRAFT', 'AI_PARSED', 'remind me tomorrow morning to take my pill');
    RAISE NOTICE 'PASS: DB-024 valid AI draft (no time yet, unconfirmed) accepted';
    PERFORM pg_temp.expect_error(format($q$INSERT INTO reminders (user_id,title,remind_at,status,source,confirmed_at) VALUES (999999999,'x','2030-01-01 08:00+00','CONFIRMED','MANUAL',now())$q$), '23503', 'DB-025 reminder for non-existent user rejected');

    -- FAMILY / CONSENT / DELIVERY
    INSERT INTO family_contacts (user_id, full_name, relationship, email) VALUES (p1, 'Test Family', 'Daughter', 'family@example.test') RETURNING id INTO fc;
    PERFORM pg_temp.expect_error(format($q$INSERT INTO family_contacts (user_id,full_name) VALUES (%s,'No contact info')$q$, p1), '23514', 'DB-026 family contact without phone/email rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO notification_settings (family_contact_id,channel,is_enabled,consent_given) VALUES (%s,'EMAIL',TRUE,FALSE)$q$, fc), '23514', 'DB-027 enabled notifications without consent rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO notification_settings (family_contact_id,channel,consent_given) VALUES (%s,'EMAIL',TRUE)$q$, fc), '23514', 'DB-028 consent without timestamp rejected');
    INSERT INTO notification_settings (family_contact_id, channel, is_enabled, consent_given, consent_given_at, notify_reminders)
        VALUES (fc, 'EMAIL', TRUE, TRUE, now(), TRUE);
    RAISE NOTICE 'PASS: DB-029 valid consented settings accepted';
    PERFORM pg_temp.expect_error(format($q$INSERT INTO notification_settings (family_contact_id,channel) VALUES (%s,'SMS')$q$, fc), '23505', 'DB-030 second settings row for same contact rejected');

    INSERT INTO reminders (user_id, title, remind_at, status, confirmed_at, notify_family)
        VALUES (p1, 'Walk', '2030-01-01 08:00+00', 'CONFIRMED', now(), TRUE) RETURNING id INTO rem;
    INSERT INTO notification_deliveries (reminder_id, family_contact_id, channel) VALUES (rem, fc, 'EMAIL');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO notification_deliveries (reminder_id,family_contact_id,channel) VALUES (%s,%s,'EMAIL')$q$, rem, fc), '23505', 'DB-031 duplicate delivery for reminder+contact rejected');

    -- CASCADE / RESTRICT RULES
    DELETE FROM family_contacts WHERE id = fc;
    IF EXISTS (SELECT 1 FROM notification_settings WHERE family_contact_id = fc)
       OR EXISTS (SELECT 1 FROM notification_deliveries WHERE family_contact_id = fc) THEN
        RAISE EXCEPTION 'FAIL: DB-032 deleting a family contact must cascade to settings and delivery history';
    END IF;
    RAISE NOTICE 'PASS: DB-032 family contact deletion cascades to settings and deliveries';
    PERFORM pg_temp.expect_error(format($q$DELETE FROM users WHERE id=%s$q$, u_d1), '23503', 'DB-033 deleting a user that owns a doctor profile is restricted');

    -- AI ASSESSMENT
    PERFORM pg_temp.expect_error(format($q$INSERT INTO ai_assessments (user_id,symptom_text,engine) VALUES (%s,'headache','MAGIC')$q$, p1), '23514', 'DB-034 invalid engine rejected');
    INSERT INTO ai_assessments (user_id, symptom_text, recommended_specialty_id, is_emergency, engine)
        VALUES (p1, 'synthetic symptom text', sp, FALSE, 'RULE_BASED');
    RAISE NOTICE 'PASS: DB-035 valid assessment accepted';

    -- =====================================================================
    -- v2 extension (DB-036 ...)
    -- =====================================================================

    -- NATIONAL ID
    PERFORM pg_temp.expect_error($q$INSERT INTO users (email,password_hash,full_name,national_id,role_id) VALUES ('nid.dup@example.test','x','Dup NID','1000000001',1)$q$, '23505', 'DB-036 duplicate national_id rejected');
    PERFORM pg_temp.expect_error($q$INSERT INTO users (email,password_hash,full_name,national_id,role_id) VALUES ('nid.short@example.test','x','Short NID','123456789',1)$q$, '23514', 'DB-037 national_id with 9 digits rejected');
    PERFORM pg_temp.expect_error($q$INSERT INTO users (email,password_hash,full_name,national_id,role_id) VALUES ('nid.long@example.test','x','Long NID','12345678901',1)$q$, '22001', 'DB-037 national_id with 11 digits rejected (column length)');
    PERFORM pg_temp.expect_error($q$INSERT INTO users (email,password_hash,full_name,national_id,role_id) VALUES ('nid.alpha@example.test','x','Alpha NID','10000000ab',1)$q$, '23514', 'DB-038 non-numeric national_id rejected');
    PERFORM pg_temp.expect_error($q$INSERT INTO users (email,password_hash,full_name,national_id,role_id) VALUES ('nid.persian@example.test','x','Persian digits NID',U&'\06F1\06F2\06F3\06F4\06F5\06F6\06F7\06F8\06F9\06F0',1)$q$, '23514', 'DB-038 Persian-digit national_id rejected (application must normalise to ASCII digits)');
    PERFORM pg_temp.expect_error($q$INSERT INTO users (email,password_hash,full_name,role_id) VALUES ('nid.null@example.test','x','No NID',1)$q$, '23502', 'DB-039 missing national_id rejected');

    -- USER SECURITY FIELDS
    PERFORM pg_temp.expect_error($q$INSERT INTO users (email,password_hash,full_name,national_id,role_id,failed_login_attempts) VALUES ('neg.attempts@example.test','x','Neg attempts','9000000003',1,-1)$q$, '23514', 'DB-040 negative failed_login_attempts rejected');
    SELECT failed_login_attempts, last_login_at, password_changed_at INTO r FROM users WHERE id = p1;
    IF r.failed_login_attempts <> 0 OR r.last_login_at IS NOT NULL OR r.password_changed_at IS NULL THEN
        RAISE EXCEPTION 'FAIL: DB-041 new user defaults (failed_login_attempts=0, last_login_at NULL, password_changed_at set) not met';
    END IF;
    UPDATE users SET failed_login_attempts = failed_login_attempts + 1, last_login_at = now() WHERE id = p1;
    RAISE NOTICE 'PASS: DB-041 new-user security defaults correct and counters updatable';

    -- DOCTOR LOCATION
    PERFORM pg_temp.expect_error(format($q$UPDATE doctors SET latitude=91, longitude=10 WHERE id=%s$q$, d1), '23514', 'DB-042 latitude above 90 rejected');
    PERFORM pg_temp.expect_error(format($q$UPDATE doctors SET latitude=10, longitude=181 WHERE id=%s$q$, d1), '23514', 'DB-043 longitude above 180 rejected');
    PERFORM pg_temp.expect_error(format($q$UPDATE doctors SET latitude=10 WHERE id=%s$q$, d1), '23514', 'DB-044 latitude without longitude rejected');
    PERFORM pg_temp.expect_error(format($q$UPDATE doctors SET clinic_address='   ' WHERE id=%s$q$, d1), '23514', 'DB-045 blank clinic_address rejected');
    UPDATE doctors SET clinic_address = 'Test Clinic, Street 1', latitude = 35.689200, longitude = 51.389000 WHERE id = d1;
    IF NOT EXISTS (SELECT 1 FROM doctors WHERE id = d1 AND clinic_address = 'Test Clinic, Street 1' AND latitude = 35.689200 AND longitude = 51.389000) THEN
        RAISE EXCEPTION 'FAIL: DB-046 doctor location not stored';
    END IF;
    UPDATE doctors SET latitude = 90, longitude = -180 WHERE id = d2;
    UPDATE doctors SET clinic_address = NULL, latitude = NULL, longitude = NULL WHERE id = d2;
    RAISE NOTICE 'PASS: DB-046 valid doctor location stored, boundary values accepted, location can be cleared';

    -- FIXTURES for reviews / documents / prescriptions / sessions
    INSERT INTO availability_slots (doctor_id, start_at, end_at, session_type_code, meeting_url)
        VALUES (d1, '2030-02-01 09:00+00', '2030-02-01 09:30+00', 'VIRTUAL', 'https://meet.jit.si/hamyar-test-room-4') RETURNING id INTO s4;
    INSERT INTO availability_slots (doctor_id, start_at, end_at, session_type_code, location_address)
        VALUES (d1, '2030-02-01 09:30+00', '2030-02-01 10:00+00', 'IN_PERSON', 'Test Clinic, Room 5') RETURNING id INTO s5;
    INSERT INTO availability_slots (doctor_id, start_at, end_at, session_type_code, meeting_url)
        VALUES (d2, '2030-02-01 09:00+00', '2030-02-01 09:30+00', 'VIRTUAL', 'https://meet.jit.si/hamyar-test-room-6') RETURNING id INTO s6;
    INSERT INTO appointments (patient_id, doctor_id, slot_id, start_at, end_at, status)
        VALUES (p1, d1, s4, '2030-02-01 09:00+00', '2030-02-01 09:30+00', 'COMPLETED') RETURNING id INTO a_v;     -- VIRTUAL, COMPLETED
    INSERT INTO appointments (patient_id, doctor_id, slot_id, start_at, end_at, status)
        VALUES (p2, d1, s5, '2030-02-01 09:30+00', '2030-02-01 10:00+00', 'CONFIRMED') RETURNING id INTO a_ip;   -- IN_PERSON, CONFIRMED
    INSERT INTO appointments (patient_id, doctor_id, slot_id, start_at, end_at, status)
        VALUES (p2, d2, s6, '2030-02-01 09:00+00', '2030-02-01 09:30+00', 'CONFIRMED') RETURNING id INTO a_v2;   -- VIRTUAL, CONFIRMED

    -- DOCTOR REVIEWS
    PERFORM pg_temp.expect_error(format($q$INSERT INTO doctor_reviews (doctor_id,patient_id,appointment_id,rating) VALUES (%s,%s,%s,5)$q$, d1, p2, a_ip), '23000', 'DB-047 review of a non-COMPLETED appointment rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO doctor_reviews (doctor_id,patient_id,appointment_id,rating) VALUES (%s,%s,%s,0)$q$, d1, p1, a_v), '23514', 'DB-048 rating 0 rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO doctor_reviews (doctor_id,patient_id,appointment_id,rating) VALUES (%s,%s,%s,6)$q$, d1, p1, a_v), '23514', 'DB-049 rating 6 rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO doctor_reviews (doctor_id,patient_id,appointment_id,rating,comment) VALUES (%s,%s,%s,4,'   ')$q$, d1, p1, a_v), '23514', 'DB-050 blank comment rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO doctor_reviews (doctor_id,patient_id,appointment_id,rating,is_approved) VALUES (%s,%s,%s,4,TRUE)$q$, d1, p1, a_v), '23514', 'DB-051 approved review without approved_by rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO doctor_reviews (doctor_id,patient_id,appointment_id,rating,approved_by) VALUES (%s,%s,%s,4,%s)$q$, d1, p1, a_v, adm), '23514', 'DB-052 approved_by on a not-approved review rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO doctor_reviews (doctor_id,patient_id,appointment_id,rating) VALUES (%s,%s,%s,4)$q$, d2, p1, a_v), '23503', 'DB-053 review whose doctor differs from the appointment rejected');
    INSERT INTO doctor_reviews (doctor_id, patient_id, appointment_id, rating, comment)
        VALUES (d1, p1, a_v, 5, '<REVIEW_TEXT>') RETURNING id INTO rv;
    IF EXISTS (SELECT 1 FROM doctor_reviews WHERE id = rv AND (is_approved OR approved_by IS NOT NULL)) THEN
        RAISE EXCEPTION 'FAIL: DB-054 a new review must start unapproved';
    END IF;
    RAISE NOTICE 'PASS: DB-054 valid review on a COMPLETED appointment accepted (starts unapproved)';
    PERFORM pg_temp.expect_error(format($q$INSERT INTO doctor_reviews (doctor_id,patient_id,appointment_id,rating) VALUES (%s,%s,%s,3)$q$, d1, p1, a_v), '23505', 'DB-055 second review for the same appointment rejected');
    UPDATE doctor_reviews SET is_approved = TRUE, approved_by = adm WHERE id = rv;
    RAISE NOTICE 'PASS: DB-056 review approved by an admin accepted';

    -- MEDICAL DOCUMENTS
    PERFORM pg_temp.expect_error(format($q$INSERT INTO medical_documents (appointment_id,uploaded_by_user_id,file_name,storage_key,mime_type,file_size) VALUES (%s,%s,'a.pdf','docs/test/ip-1.pdf','application/pdf',100)$q$, a_ip, p2), '23000', 'DB-057 document for an IN_PERSON appointment rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO medical_documents (appointment_id,uploaded_by_user_id,file_name,storage_key,mime_type,file_size) VALUES (%s,%s,'a.pdf','docs/test/x-1.pdf','application/pdf',100)$q$, a_v, p2), '23000', 'DB-058 upload by a user who is neither patient nor doctor rejected');
    INSERT INTO medical_documents (appointment_id, uploaded_by_user_id, file_name, storage_key, mime_type, file_size)
        VALUES (a_v, p1, 'lab-result.pdf', 'docs/test/0001.pdf', 'application/pdf', 1024) RETURNING id INTO doc1;
    RAISE NOTICE 'PASS: DB-059 upload by the patient of a VIRTUAL appointment accepted';
    INSERT INTO medical_documents (appointment_id, uploaded_by_user_id, file_name, storage_key, mime_type, file_size)
        VALUES (a_v, u_d1, 'scan.png', 'docs/test/0002.png', 'image/png', 2048) RETURNING id INTO doc2;
    RAISE NOTICE 'PASS: DB-060 upload by the doctor of the appointment accepted';
    PERFORM pg_temp.expect_error(format($q$INSERT INTO medical_documents (appointment_id,uploaded_by_user_id,file_name,storage_key,mime_type,file_size) VALUES (%s,%s,'a.exe','docs/test/0003.exe','application/x-msdownload',100)$q$, a_v, p1), '23514', 'DB-061 disallowed mime type rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO medical_documents (appointment_id,uploaded_by_user_id,file_name,storage_key,mime_type,file_size) VALUES (%s,%s,'a.pdf','docs/test/0004.pdf','application/pdf',0)$q$, a_v, p1), '23514', 'DB-062 empty file (size 0) rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO medical_documents (appointment_id,uploaded_by_user_id,file_name,storage_key,mime_type,file_size) VALUES (%s,%s,'a.pdf','docs/test/0005.pdf','application/pdf',10485761)$q$, a_v, p1), '23514', 'DB-062 file above 10 MiB rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO medical_documents (appointment_id,uploaded_by_user_id,file_name,storage_key,mime_type,file_size) VALUES (%s,%s,'a/b.pdf','docs/test/0006.pdf','application/pdf',100)$q$, a_v, p1), '23514', 'DB-063 file_name with "/" rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO medical_documents (appointment_id,uploaded_by_user_id,file_name,storage_key,mime_type,file_size) VALUES (%s,%s,'a\b.pdf','docs/test/0007.pdf','application/pdf',100)$q$, a_v, p1), '23514', 'DB-063 file_name with backslash rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO medical_documents (appointment_id,uploaded_by_user_id,file_name,storage_key,mime_type,file_size) VALUES (%s,%s,'b.pdf','docs/test/0001.pdf','application/pdf',100)$q$, a_v, p1), '23505', 'DB-064 duplicate storage_key rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO medical_documents (appointment_id,uploaded_by_user_id,file_name,storage_key,mime_type,file_size) VALUES (%s,%s,'b.pdf','docs/../etc/passwd','application/pdf',100)$q$, a_v, p1), '23514', 'DB-065 storage_key with ".." rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO medical_documents (appointment_id,uploaded_by_user_id,file_name,storage_key,mime_type,file_size) VALUES (%s,%s,'b.pdf','/abs/path.pdf','application/pdf',100)$q$, a_v, p1), '23514', 'DB-065 absolute storage_key rejected');

    -- DOCUMENT ACCESS LOGS
    PERFORM pg_temp.expect_error(format($q$INSERT INTO document_access_logs (document_id,accessed_by,action) VALUES (%s,%s,'DELETE')$q$, doc1, p1), '23514', 'DB-066 invalid access action rejected');
    INSERT INTO document_access_logs (document_id, accessed_by, action) VALUES (doc1, p1, 'VIEW');
    INSERT INTO document_access_logs (document_id, accessed_by, action) VALUES (doc1, u_d1, 'DOWNLOAD');
    RAISE NOTICE 'PASS: DB-067 VIEW and DOWNLOAD access log rows accepted';
    PERFORM pg_temp.expect_error(format($q$DELETE FROM medical_documents WHERE id=%s$q$, doc1), '23503', 'DB-068 deleting a document that has access logs is restricted');

    -- PRESCRIPTIONS
    INSERT INTO prescriptions (appointment_id, doctor_id, patient_id, notes) VALUES (a_v, d1, p1, '<NOTES>') RETURNING id INTO pr;
    INSERT INTO prescription_items (prescription_id, medication_name, dosage, frequency)
        VALUES (pr, '<DRUG_NAME>', '<DOSAGE>', '<FREQUENCY>') RETURNING id INTO pit;
    IF NOT EXISTS (SELECT 1 FROM prescriptions WHERE id = pr AND status = 'DRAFT' AND issued_at IS NULL) THEN
        RAISE EXCEPTION 'FAIL: DB-069 a new prescription must start as DRAFT without issued_at';
    END IF;
    RAISE NOTICE 'PASS: DB-069 draft prescription with one item accepted';
    PERFORM pg_temp.expect_error(format($q$INSERT INTO prescriptions (appointment_id,doctor_id,patient_id) VALUES (%s,%s,%s)$q$, a_v, d2, p1), '23503', 'DB-070 prescription by a doctor who is not the appointment doctor rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO prescriptions (appointment_id,doctor_id,patient_id) VALUES (%s,%s,%s)$q$, a_v, d1, p2), '23503', 'DB-070 prescription for a patient who is not the appointment patient rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO prescriptions (appointment_id,doctor_id,patient_id,status) VALUES (%s,%s,%s,'DISPENSED')$q$, a_v, d1, p1), '23514', 'DB-071 invalid prescription status rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO prescriptions (appointment_id,doctor_id,patient_id,status) VALUES (%s,%s,%s,'ISSUED')$q$, a_v, d1, p1), '23514', 'DB-072 ISSUED without issued_at rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO prescriptions (appointment_id,doctor_id,patient_id,status,issued_at) VALUES (%s,%s,%s,'DRAFT',now())$q$, a_v, d1, p1), '23514', 'DB-073 DRAFT with issued_at rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO prescription_items (prescription_id,medication_name,dosage,frequency) VALUES (%s,'   ','<DOSAGE>','<FREQUENCY>')$q$, pr), '23514', 'DB-074 blank medication_name rejected');
    PERFORM pg_temp.expect_error($q$INSERT INTO prescription_items (prescription_id,medication_name,dosage,frequency) VALUES (999999999,'<DRUG_NAME>','<DOSAGE>','<FREQUENCY>')$q$, '23503', 'DB-075 item for a non-existent prescription rejected');
    PERFORM pg_temp.expect_error(format($q$DELETE FROM prescriptions WHERE id=%s$q$, pr), '23503', 'DB-076 deleting a prescription that has items is restricted');
    UPDATE prescriptions SET status = 'ISSUED', issued_at = now() WHERE id = pr;
    UPDATE prescriptions SET status = 'CANCELLED' WHERE id = pr;
    RAISE NOTICE 'PASS: DB-077 prescription DRAFT -> ISSUED -> CANCELLED transitions accepted';

    -- REMINDER ACTIONS
    INSERT INTO reminder_actions (reminder_id, user_id, action) VALUES (rem, p1, 'DONE');
    INSERT INTO reminder_actions (reminder_id, user_id, action) VALUES (rem, p1, 'SNOOZE');
    INSERT INTO reminder_actions (reminder_id, user_id, action) VALUES (rem, p1, 'DISMISS');
    RAISE NOTICE 'PASS: DB-078 DONE, SNOOZE and DISMISS actions accepted';
    PERFORM pg_temp.expect_error(format($q$INSERT INTO reminder_actions (reminder_id,user_id,action) VALUES (%s,%s,'IGNORE')$q$, rem, p1), '23514', 'DB-079 invalid reminder action rejected');
    PERFORM pg_temp.expect_error(format($q$INSERT INTO reminder_actions (reminder_id,user_id,action) VALUES (%s,%s,'DONE')$q$, rem, p2), '23503', 'DB-080 action by a user who does not own the reminder rejected');
    INSERT INTO reminders (user_id, title, remind_at, status, confirmed_at)
        VALUES (p1, 'Temp', '2030-01-01 08:30+00', 'CONFIRMED', now()) RETURNING id INTO rem2;
    INSERT INTO reminder_actions (reminder_id, user_id, action) VALUES (rem2, p1, 'DONE');
    DELETE FROM reminders WHERE id = rem2;
    IF EXISTS (SELECT 1 FROM reminder_actions WHERE reminder_id = rem2) THEN
        RAISE EXCEPTION 'FAIL: DB-081 deleting a reminder must cascade to its actions';
    END IF;
    RAISE NOTICE 'PASS: DB-081 reminder deletion cascades to reminder_actions';

    -- VIRTUAL SESSIONS
    PERFORM pg_temp.expect_error(format($q$INSERT INTO virtual_sessions (appointment_id) VALUES (%s)$q$, a_ip), '23000', 'DB-082 session for an IN_PERSON appointment rejected');
    INSERT INTO virtual_sessions (appointment_id) VALUES (a_v2) RETURNING id INTO vs;
    IF NOT EXISTS (SELECT 1 FROM virtual_sessions WHERE id = vs AND status = 'SCHEDULED' AND started_at IS NULL AND ended_at IS NULL) THEN
        RAISE EXCEPTION 'FAIL: DB-083 a new session must be SCHEDULED without times';
    END IF;
    RAISE NOTICE 'PASS: DB-083 SCHEDULED session for a VIRTUAL appointment accepted';
    PERFORM pg_temp.expect_error(format($q$INSERT INTO virtual_sessions (appointment_id) VALUES (%s)$q$, a_v2), '23505', 'DB-084 second session for the same appointment rejected');
    PERFORM pg_temp.expect_error(format($q$UPDATE virtual_sessions SET status='COMPLETED', started_at=now() WHERE id=%s$q$, vs), '23514', 'DB-085 COMPLETED session without ended_at rejected');
    PERFORM pg_temp.expect_error(format($q$UPDATE virtual_sessions SET status='COMPLETED', started_at='2030-02-01 09:30+00', ended_at='2030-02-01 09:00+00' WHERE id=%s$q$, vs), '23514', 'DB-086 session ending before it started rejected');
    PERFORM pg_temp.expect_error(format($q$UPDATE virtual_sessions SET status='IN_PROGRESS', started_at=now(), ended_at=now() WHERE id=%s$q$, vs), '23514', 'DB-087 IN_PROGRESS session with ended_at rejected');
    PERFORM pg_temp.expect_error(format($q$UPDATE virtual_sessions SET recording_url='https://rec.example/x' WHERE id=%s$q$, vs), '23514', 'DB-088 recording_url on a session that never started rejected');
    PERFORM pg_temp.expect_error(format($q$UPDATE virtual_sessions SET status='IN_PROGRESS', started_at=now(), recording_url='http://rec.example/x' WHERE id=%s$q$, vs), '23514', 'DB-088 non-https recording_url rejected');
    UPDATE virtual_sessions SET status = 'IN_PROGRESS', started_at = '2030-02-01 09:00+00' WHERE id = vs;
    UPDATE virtual_sessions SET status = 'COMPLETED', ended_at = '2030-02-01 09:25+00' WHERE id = vs;
    RAISE NOTICE 'PASS: DB-089 session lifecycle SCHEDULED -> IN_PROGRESS -> COMPLETED accepted';

    -- AUDIT LOG
    PERFORM set_config('hamyar.user_id', adm::text, true);
    UPDATE appointments SET reason = 'audit test' WHERE id = a_ip;
    PERFORM set_config('hamyar.user_id', '', true);
    IF NOT EXISTS (SELECT 1 FROM audit_logs WHERE table_name = 'appointments' AND record_id = a_ip AND action = 'UPDATE'
                   AND changed_by = adm AND old_data ->> 'reason' IS NULL AND new_data ->> 'reason' = 'audit test') THEN
        RAISE EXCEPTION 'FAIL: DB-090 appointment UPDATE must be logged with actor, old and new data';
    END IF;
    RAISE NOTICE 'PASS: DB-090 appointment UPDATE logged with actor from hamyar.user_id, old and new data';

    SELECT count(*) INTO n1 FROM audit_logs WHERE table_name = 'appointments' AND record_id = a_ip AND action = 'INSERT' AND changed_by IS NULL;
    IF n1 <> 1 THEN
        RAISE EXCEPTION 'FAIL: DB-091 appointment INSERT must be logged once with NULL actor when hamyar.user_id is not set (found %)', n1;
    END IF;
    RAISE NOTICE 'PASS: DB-091 appointment INSERT logged with NULL actor when hamyar.user_id is unset';

    IF NOT EXISTS (SELECT 1 FROM audit_logs WHERE table_name = 'prescriptions' AND record_id = pr AND action = 'UPDATE'
                   AND old_data ->> 'status' = 'DRAFT' AND new_data ->> 'status' = 'ISSUED') THEN
        RAISE EXCEPTION 'FAIL: DB-092 prescription status change DRAFT -> ISSUED must be logged';
    END IF;
    RAISE NOTICE 'PASS: DB-092 prescription status change logged with old and new status';

    IF NOT EXISTS (SELECT 1 FROM audit_logs WHERE table_name = 'prescription_items' AND record_id = pit AND action = 'INSERT')
       OR NOT EXISTS (SELECT 1 FROM audit_logs WHERE table_name = 'medical_documents' AND record_id = doc1 AND action = 'INSERT') THEN
        RAISE EXCEPTION 'FAIL: DB-093 prescription item and medical document INSERTs must be logged';
    END IF;
    RAISE NOTICE 'PASS: DB-093 prescription item and medical document INSERTs logged';

    SELECT count(*) INTO n1 FROM audit_logs WHERE table_name = 'appointments' AND record_id = a_ip;
    UPDATE appointments SET reason = reason WHERE id = a_ip;
    SELECT count(*) INTO n2 FROM audit_logs WHERE table_name = 'appointments' AND record_id = a_ip;
    IF n1 <> n2 THEN
        RAISE EXCEPTION 'FAIL: DB-094 a no-op UPDATE must not be logged (% -> %)', n1, n2;
    END IF;
    RAISE NOTICE 'PASS: DB-094 no-op UPDATE not logged';

    DELETE FROM prescription_items WHERE id = pit;
    IF NOT EXISTS (SELECT 1 FROM audit_logs WHERE table_name = 'prescription_items' AND record_id = pit AND action = 'DELETE'
                   AND old_data IS NOT NULL AND new_data IS NULL) THEN
        RAISE EXCEPTION 'FAIL: DB-095 DELETE must be logged with old_data only';
    END IF;
    RAISE NOTICE 'PASS: DB-095 DELETE logged with old_data only';

    SELECT count(*) INTO n1 FROM audit_logs;
    PERFORM pg_temp.expect_error(format($q$INSERT INTO appointments (patient_id,doctor_id,slot_id,start_at,end_at,status) VALUES (%s,%s,%s,'2030-01-01 09:00+00','2030-01-01 09:30+00','PENDING')$q$, p2, d1, s1), '23505,23P01', 'DB-096 rejected booking attempt');
    SELECT count(*) INTO n2 FROM audit_logs;
    IF n1 <> n2 THEN
        RAISE EXCEPTION 'FAIL: DB-096 a rejected statement must leave no audit row (% -> %)', n1, n2;
    END IF;
    RAISE NOTICE 'PASS: DB-096 rejected statement leaves no audit row';

    PERFORM pg_temp.expect_error($q$INSERT INTO audit_logs (table_name,record_id,action,new_data) VALUES ('users',1,'INSERT','{}'::jsonb)$q$, '23514', 'DB-097 audit entry for a non-audited table rejected');
    PERFORM pg_temp.expect_error($q$INSERT INTO audit_logs (table_name,record_id,action,old_data,new_data) VALUES ('appointments',1,'INSERT','{}'::jsonb,'{}'::jsonb)$q$, '23514', 'DB-098 INSERT audit entry with old_data rejected');
    PERFORM pg_temp.expect_error($q$INSERT INTO audit_logs (table_name,record_id,action,old_data) VALUES ('appointments',1,'UPDATE','{}'::jsonb)$q$, '23514', 'DB-098 UPDATE audit entry without new_data rejected');
    PERFORM pg_temp.expect_error($q$INSERT INTO audit_logs (table_name,record_id,action,old_data,new_data) VALUES ('appointments',1,'DELETE','{}'::jsonb,'{}'::jsonb)$q$, '23514', 'DB-098 DELETE audit entry with new_data rejected');
    PERFORM pg_temp.expect_error($q$INSERT INTO audit_logs (table_name,record_id,action,changed_by,new_data) VALUES ('appointments',1,'INSERT',999999999,'{}'::jsonb)$q$, '23503', 'DB-099 audit entry with unknown changed_by rejected');
END $$;

ROLLBACK;
