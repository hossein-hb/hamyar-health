-- A reminder is now a single occurrence; the repeat rule is gone from the model and the API.

ALTER TABLE reminders DROP CONSTRAINT IF EXISTS ck_reminders_repeat;
ALTER TABLE reminders DROP CONSTRAINT IF EXISTS ck_reminders_appt_no_repeat;
ALTER TABLE reminders DROP COLUMN IF EXISTS repeat_rule;
