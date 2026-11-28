-- A reminder now serves an appointment or the preparation for one. Existing rows of the removed
-- categories become PREPARATION, which is the closest remaining meaning (medication and general
-- reminders were both "something to do before/around a visit").

UPDATE reminders
   SET type = 'PREPARATION'
 WHERE type IN ('MEDICATION', 'DAILY', 'OTHER');

ALTER TABLE reminders DROP CONSTRAINT ck_reminders_type;
ALTER TABLE reminders ALTER COLUMN type SET DEFAULT 'PREPARATION';
ALTER TABLE reminders ADD CONSTRAINT ck_reminders_type
    CHECK (type IN ('APPOINTMENT', 'PREPARATION'));
