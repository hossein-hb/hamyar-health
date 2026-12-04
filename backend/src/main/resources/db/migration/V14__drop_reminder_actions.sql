-- The append-only reminder action history is no longer needed: the reminder's own state
-- (CONFIRMED / DISMISSED / COMPLETED / CANCELLED) is the single source of truth and nothing reads
-- the action rows. Dropping the table removes its indexes (ix_ractions_reminder, ix_ractions_user)
-- and its constraints (fk_ractions_reminder, ck_ractions_action) with it.

DROP TABLE IF EXISTS reminder_actions;
