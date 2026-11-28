-- Reminder delivery state: the scheduler sends each occurrence once and records it here. The
-- partial index is exactly the poll of the dispatcher (due, confirmed, not yet sent).

ALTER TABLE reminders ADD COLUMN notification_sent_at TIMESTAMPTZ;

CREATE INDEX ix_reminders_due_notification
    ON reminders (remind_at)
    WHERE status = 'CONFIRMED' AND notification_sent_at IS NULL;
