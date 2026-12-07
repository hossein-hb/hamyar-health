-- V17: per-reminder activation and a two-field offset (hours + minutes).
--
-- Until now the offset of a reminder was one nullable `lead_time_minutes` (NULL = follow the
-- account preference). The product now shows a switch and two independent inputs per reminder, so
-- the offset is stored as hours + minutes and the switch as `is_active`. `lead_time_minutes` stays
-- as the total-minutes mirror the scheduler, the existing API and the realignment already read;
-- `ReminderService` keeps the three in step.

ALTER TABLE reminders
    ADD COLUMN is_active             BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN remind_before_hours   INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN remind_before_minutes INTEGER NOT NULL DEFAULT 0;

-- Hours never go negative, minutes stay a real minute part (0…59), and the total keeps the
-- documented window of the account preference (5 minutes … 24 hours) so the two can never
-- disagree with ck_prefs_reminder_lead_time.
ALTER TABLE reminders ADD CONSTRAINT ck_reminders_remind_before_hours
    CHECK (remind_before_hours BETWEEN 0 AND 24);
ALTER TABLE reminders ADD CONSTRAINT ck_reminders_remind_before_minutes
    CHECK (remind_before_minutes BETWEEN 0 AND 59);
ALTER TABLE reminders ADD CONSTRAINT ck_reminders_remind_before_total
    CHECK (remind_before_hours * 60 + remind_before_minutes BETWEEN 5 AND 1440);

-- Backfill: the reminder's own value when it has one, otherwise the account preference, otherwise
-- the documented default of one hour. Nothing is lost, so every existing reminder keeps its time.
UPDATE reminders r
   SET remind_before_hours   = COALESCE(r.lead_time_minutes, p.reminder_lead_time_minutes, 60) / 60,
       remind_before_minutes = COALESCE(r.lead_time_minutes, p.reminder_lead_time_minutes, 60) % 60
  FROM users u
  LEFT JOIN user_preferences p ON p.user_id = u.id
 WHERE u.id = r.user_id;

-- The switch mirrors the states the product already used for "off": a dismissed reminder was
-- switched off by the user and a completed one has already fired.
UPDATE reminders SET is_active = FALSE WHERE status IN ('DISMISSED', 'COMPLETED');

-- Re-derive the occurrence of every reminder that can still fire, so a stored time always equals
-- appointment.start_at - (hours * 60 + minutes). Already delivered rows keep their history.
UPDATE reminders r
   SET remind_at = a.start_at
                   - make_interval(mins => r.remind_before_hours * 60 + r.remind_before_minutes)
  FROM appointments a
 WHERE a.id = r.appointment_id
   AND r.status = 'CONFIRMED'
   AND r.notification_sent_at IS NULL;
