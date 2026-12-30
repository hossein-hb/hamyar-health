-- V48: drop the V43 JAAS doctor call start objects.
-- V43 was removed from the codebase; this migration brings databases that
-- already applied it back in line with fresh databases. IF EXISTS guards
-- make it a no-op where V43 never ran.

ALTER TABLE virtual_sessions
    DROP CONSTRAINT IF EXISTS ck_vsessions_call_start_pair;

ALTER TABLE virtual_sessions
    DROP CONSTRAINT IF EXISTS ck_vsessions_call_start_status;

ALTER TABLE virtual_sessions
    DROP CONSTRAINT IF EXISTS fk_vsessions_call_started_by;

ALTER TABLE virtual_sessions
    DROP COLUMN IF EXISTS call_started_by_user_id;

ALTER TABLE virtual_sessions
    DROP COLUMN IF EXISTS call_started_at;
