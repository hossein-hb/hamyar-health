-- V21: binding of a verified JaaS event to the virtual session whose room it names (P2-03).
--
-- The room already has one home in this schema: `availability_slots.meeting_url`, written by the
-- join path (`JaasRoomService` / `MeetingUrlGenerator`). This migration adds no second room column
-- and no second room generator. It only records the decision that was taken when an event was
-- processed, so a replay and the later attendance task read the same answer instead of recomputing
-- it against a model that may have changed in the meantime.
--
-- NULL means "this event names no current room of this installation": an unknown room, another App
-- ID, a rotated room of a cancelled or rescheduled appointment, an event without a usable `fqn`, or
-- an event type this layer does not map. Such a row is IGNORED and is never linked by guesswork.
--
-- No unique index is placed on `availability_slots.meeting_url`. An older installation can hold
-- duplicate hand-typed links, and the migration must not fail on that data. The mapping query treats
-- more than one candidate as ambiguous and refuses to bind (see `JaasRoomBindingHandler`).

ALTER TABLE jaas_webhook_events ADD COLUMN virtual_session_id BIGINT;

ALTER TABLE jaas_webhook_events ADD CONSTRAINT fk_jaas_events_virtual_session
    FOREIGN KEY (virtual_session_id) REFERENCES virtual_sessions (id) ON DELETE SET NULL;

-- A binding is decided only at the end of an attempt (PROCESSED or IGNORED). A queued or owned row
-- must never carry one, so a crash mid-attempt cannot leave a half-applied decision behind.
ALTER TABLE jaas_webhook_events ADD CONSTRAINT ck_jaas_events_binding CHECK (
    virtual_session_id IS NULL OR status IN ('PROCESSED', 'IGNORED')
);

-- Rebuilding one visit from its bound events, in JaaS event-time order.
CREATE INDEX ix_jaas_events_virtual_session ON jaas_webhook_events (virtual_session_id, event_ts)
    WHERE virtual_session_id IS NOT NULL;
