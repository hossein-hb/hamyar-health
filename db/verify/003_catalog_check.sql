-- Catalog self-test for the Hamyar schema v2: counts and names must match docs/B1-07-ERD.md.
-- Read-only (only SELECTs and a temporary function); safe on any database that has been initialised.
-- Run:  docker compose exec -T postgres psql -U hamyar_user -d hamyar_test -v ON_ERROR_STOP=1 < db/verify/003_catalog_check.sql
-- Expected: 7 lines 'PASS: CAT-00x ...' and no 'FAIL'.

DO $$
DECLARE
    expected_tables text[] := ARRAY[
        'ai_assessments', 'appointments', 'audit_logs', 'availability_slots', 'doctor_reviews', 'doctors',
        'document_access_logs', 'family_contacts', 'medical_documents', 'notification_deliveries',
        'notification_settings', 'prescription_items', 'prescriptions', 'reminder_actions', 'reminders',
        'roles', 'session_types', 'specialties', 'users', 'virtual_sessions'];
    actual_tables text[];
    n bigint;
BEGIN
    SELECT array_agg(table_name::text ORDER BY table_name) INTO actual_tables
      FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE';
    IF actual_tables IS DISTINCT FROM expected_tables THEN
        RAISE EXCEPTION 'FAIL: CAT-001 table list differs. Actual: %', actual_tables;
    END IF;
    RAISE NOTICE 'PASS: CAT-001 exactly the 20 expected tables exist';

    SELECT count(*) INTO n FROM pg_constraint WHERE contype = 'f' AND connamespace = 'public'::regnamespace;
    IF n <> 28 THEN RAISE EXCEPTION 'FAIL: CAT-002 expected 28 foreign keys, found %', n; END IF;
    RAISE NOTICE 'PASS: CAT-002 28 foreign key constraints (34 ERD relationship lines = 28 + 6 carried by composite FKs)';

    SELECT count(*) INTO n FROM pg_constraint
     WHERE contype = 'f' AND connamespace = 'public'::regnamespace AND array_length(conkey, 1) > 1;
    IF n <> 4 THEN RAISE EXCEPTION 'FAIL: CAT-003 expected 4 composite foreign keys, found %', n; END IF;
    RAISE NOTICE 'PASS: CAT-003 4 composite foreign keys (appointments_slot, reviews_appointment, presc_appointment, ractions_reminder)';

    SELECT count(*) INTO n FROM pg_trigger WHERE NOT tgisinternal;
    IF n <> 8 THEN RAISE EXCEPTION 'FAIL: CAT-004 expected 8 user triggers, found %', n; END IF;
    RAISE NOTICE 'PASS: CAT-004 8 user triggers (4 validation triggers + 4 audit triggers)';

    SELECT count(*) INTO n FROM pg_constraint WHERE contype = 'x' AND connamespace = 'public'::regnamespace;
    IF n <> 3 THEN RAISE EXCEPTION 'FAIL: CAT-005 expected 3 exclusion constraints, found %', n; END IF;
    RAISE NOTICE 'PASS: CAT-005 3 exclusion constraints';

    SELECT (SELECT count(*) FROM roles) + (SELECT count(*) FROM session_types) + (SELECT count(*) FROM specialties) INTO n;
    IF n <> 16 THEN RAISE EXCEPTION 'FAIL: CAT-006 expected 16 reference rows (4 + 2 + 10), found % (was 002_reference_data.sql loaded?)', n; END IF;
    RAISE NOTICE 'PASS: CAT-006 16 reference rows (roles 4, session_types 2, specialties 10)';

    SELECT count(*) INTO n FROM information_schema.columns
     WHERE table_schema = 'public' AND table_name = 'users'
       AND column_name IN ('national_id', 'last_login_at', 'failed_login_attempts', 'password_changed_at');
    IF n <> 4 THEN RAISE EXCEPTION 'FAIL: CAT-007 users is missing v2 columns (found % of 4)', n; END IF;
    SELECT count(*) INTO n FROM information_schema.columns
     WHERE table_schema = 'public' AND table_name = 'doctors'
       AND column_name IN ('clinic_address', 'latitude', 'longitude');
    IF n <> 3 THEN RAISE EXCEPTION 'FAIL: CAT-007 doctors is missing v2 columns (found % of 3)', n; END IF;
    RAISE NOTICE 'PASS: CAT-007 v2 columns present on users (4) and doctors (3)';
END $$;
