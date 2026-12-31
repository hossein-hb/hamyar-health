-- V49: composite indexes for the default `created_at DESC, id DESC` list sorts.
--
-- Appointments (GET /appointments, GET /doctor/me/appointments, GET /admin/appointments) and
-- support tickets (GET /tickets, GET /admin/tickets) page newest first with a stable id
-- tie-breaker. No existing index matched that order, so PostgreSQL had to sort the matching
-- rows on every page request. The direction in the index matches the ORDER BY so the planner
-- can read the requested page straight from the index.
--
-- Indexes are added only; no existing index, column, constraint or query changes.

CREATE INDEX ix_appointments_created_id
    ON appointments (created_at DESC, id DESC);

CREATE INDEX ix_ticket_created_id
    ON ticket (created_at DESC, id DESC);
