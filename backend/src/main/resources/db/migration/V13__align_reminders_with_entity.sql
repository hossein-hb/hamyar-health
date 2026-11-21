-- Align reminders table with the Reminder JPA entity.

ALTER TABLE reminders
    ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'OTHER',
    ADD COLUMN repeat_rule VARCHAR(10);

ALTER TABLE reminders
    ALTER COLUMN source SET DEFAULT 'USER';

ALTER TABLE reminders
    DROP CONSTRAINT ck_reminders_source;

ALTER TABLE reminders
    ADD CONSTRAINT ck_reminders_source
        CHECK (source IN ('USER', 'AI_PARSED', 'APPOINTMENT'));

ALTER TABLE reminders
    ADD CONSTRAINT ck_reminders_type
        CHECK (type IN ('MEDICATION', 'APPOINTMENT', 'DAILY', 'OTHER'));

ALTER TABLE reminders
    ADD CONSTRAINT ck_reminders_repeat_rule
        CHECK (
            repeat_rule IS NULL
            OR repeat_rule IN ('DAILY', 'WEEKLY', 'MONTHLY')
        );
