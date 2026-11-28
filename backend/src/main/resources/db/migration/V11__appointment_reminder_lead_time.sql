-- How long before an appointment its reminder fires. The default keeps the documented one hour;
-- the check keeps the value inside the range the API validates.

ALTER TABLE user_preferences
    ADD COLUMN reminder_lead_time_minutes INTEGER NOT NULL DEFAULT 60;

ALTER TABLE user_preferences ADD CONSTRAINT ck_prefs_reminder_lead_time
    CHECK (reminder_lead_time_minutes BETWEEN 5 AND 1440);
