-- V24: indexes for the read path of the attendance report (P2-10).
--
-- The report reads two things that grow with the whole installation, not with the visited
-- appointment, so both lookups were measured on PostgreSQL before this migration was written.
--
-- 1. The room of a visit: `availability_slots.meeting_url` had no index. Both the room binding of a
--    delivery (P2-03) and the scope check of the report (P2-09) compare the whole stored link, and
--    the planner answered with a sequential scan of every slot in the database: 50 000 slots took
--    968 shared buffers and 8.4 ms per report, and the cost grows with every slot ever created.
--    With the index the same lookup reads 7 buffers in 0.15 ms. The index is not unique: an older
--    installation can hold duplicate links, and the binding rule treats more than one candidate as
--    ambiguous instead of refusing to start.
--
-- 2. The queued events of that room: the P2-09 query filters an unbound event by the room identity
--    that intake stored (`app_id`, `room_name`, `fqn`). No existing index covers those columns, so
--    the planner scanned the whole inbox: 200 000 events took 4 451 shared buffers and 28.4 ms per
--    report. With the partial index the same query reads 40 buffers in 0.46 ms. The partial
--    predicate matches the query's own `virtual_session_id IS NULL`, and a bound row is never
--    indexed again, so the index only holds rows that still wait for an attempt.
--
-- No column, constraint or behaviour changes here. The migrations V19 to V23 stay as they are.

CREATE INDEX ix_slots_meeting_url ON availability_slots (meeting_url)
    WHERE meeting_url IS NOT NULL;

CREATE INDEX ix_jaas_events_unbound_room ON jaas_webhook_events (app_id, room_name, fqn)
    WHERE virtual_session_id IS NULL;
