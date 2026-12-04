-- A reminder is now created only by the booking flow and always belongs to exactly one
-- appointment. The manual reminder, the AI draft flow and the preparation kind are gone, so the
-- rows that cannot be attached to an appointment (manual reminders and drafts) are dropped: there
-- is no appointment to fire for them any more.
--
-- The user-facing state DISMISSED replaces the old use of CANCELLED for "the user switched the
-- notification off"; CANCELLED is now exclusively the system's state (cancelled appointment or a
-- passed time).

DELETE FROM reminders
 WHERE appointment_id IS NULL
    OR remind_at IS NULL;

-- Drafts and rejected drafts cannot be kept as rows: they are not attached to an appointment.
DELETE FROM reminders
 WHERE status IN ('DRAFT', 'REJECTED');

-- The reminder kind: the appointment is the only one (no prerequisite field exists on the
-- appointment or the doctor, so PREPARATION has no source of truth).
UPDATE reminders SET type = 'APPOINTMENT';
ALTER TABLE reminders DROP CONSTRAINT IF EXISTS ck_reminders_type;
ALTER TABLE reminders ALTER COLUMN type SET DEFAULT 'APPOINTMENT';
ALTER TABLE reminders ADD CONSTRAINT ck_reminders_type
    CHECK (type = 'APPOINTMENT');

ALTER TABLE reminders DROP CONSTRAINT IF EXISTS ck_reminders_status;
ALTER TABLE reminders ADD CONSTRAINT ck_reminders_status
    CHECK (status IN ('CONFIRMED', 'COMPLETED', 'CANCELLED', 'DISMISSED'));

-- 'source' had a single remaining value (APPOINTMENT) once the manual and AI flows were removed,
-- so the column and its constraints go away entirely.
ALTER TABLE reminders DROP CONSTRAINT IF EXISTS ck_reminders_draft_is_ai;
ALTER TABLE reminders DROP CONSTRAINT IF EXISTS ck_reminders_ai_text;
ALTER TABLE reminders DROP CONSTRAINT IF EXISTS ck_reminders_appt_link;
ALTER TABLE reminders DROP CONSTRAINT IF EXISTS ck_reminders_source;
ALTER TABLE reminders DROP COLUMN IF EXISTS source;
ALTER TABLE reminders DROP COLUMN IF EXISTS original_text;

-- An occurrence always exists, and it always has an appointment.
ALTER TABLE reminders DROP CONSTRAINT IF EXISTS ck_reminders_time_required;
ALTER TABLE reminders ALTER COLUMN remind_at SET NOT NULL;

ALTER TABLE reminders ALTER COLUMN appointment_id SET NOT NULL;

-- Optional per-reminder lead time; NULL means "use the user's reminderLeadTimeMinutes". The range
-- is the same as user_preferences.ck_prefs_reminder_lead_time (5 minutes … 24 hours).
ALTER TABLE reminders ADD COLUMN IF NOT EXISTS lead_time_minutes INTEGER;
ALTER TABLE reminders DROP CONSTRAINT IF EXISTS ck_reminders_lead_time;
ALTER TABLE reminders ADD CONSTRAINT ck_reminders_lead_time
    CHECK (lead_time_minutes IS NULL OR lead_time_minutes BETWEEN 5 AND 1440);
