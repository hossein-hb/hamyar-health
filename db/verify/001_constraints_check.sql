-- Constraint self-test for the Hamyar schema (B1-07 / B1-16 DB-001..DB-0xx).
-- Everything runs inside one transaction that is ROLLED BACK: no data persists.
-- Run:  docker compose exec -T postgres psql -U hamyar_user -d hamyar -v ON_ERROR_STOP=1 < db/verify/001_constraints_check.sql
-- Any failed expectation aborts the script with 'FAIL: ...'.
-- Uses synthetic data only. Safe against the dev DB (rollback), but prefer a fresh/disposable DB.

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
    p1 bigint; p2 bigint; u_d1 bigint; u_d2 bigint;
    d1 bigint; d2 bigint; sp int;
    s1 bigint; s2 bigint; s3 bigint;
    a1 bigint; fc bigint; rem bigint;
BEGIN
    INSERT INTO users (email, password_hash, full_name, role_id) VALUES ('patient1@example.test', 'x', 'Test Patient 1', 1) RETURNING id INTO p1;
    INSERT INTO users (email, password_hash, full_name, role_id) VALUES ('patient2@example.test', 'x', 'Test Patient 2', 2) RETURNING id INTO p2;
    INSERT INTO users (email, password_hash, full_name, role_id) VALUES ('doctor1@example.test',  'x', 'Test Doctor 1',  3) RETURNING id INTO u_d1;
    INSERT INTO users (email, password_hash, full_name, role_id) VALUES ('doctor2@example.test',  'x', 'Test Doctor 2',  3) RETURNING id INTO u_d2;
    SELECT id INTO sp FROM specialties WHERE name = 'Cardiology';
    INSERT INTO doctors (user_id, specialty_id, license_number) VALUES (u_d1, sp, 'LIC-T1') RETURNING id INTO d1;
    INSERT INTO doctors (user_id, specialty_id, license_number) VALUES (u_d2, sp, 'LIC-T2') RETURNING id INTO d2;

    -- USERS / DOCTORS
    PERFORM pg_temp.expect_error($q$INSERT INTO users (email,password_hash,full_name,role_id) VALUES ('patient1@example.test','x','Dup',1)$q$, '23505', 'DB-001 duplicate email rejected');
    PERFORM pg_temp.expect_error($q$INSERT INTO users (email,password_hash,full_name,role_id) VALUES ('UPPER@example.test','x','Upper',1)$q$, '23514', 'DB-002 non-lowercase email rejected');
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
END $$;

ROLLBACK;
