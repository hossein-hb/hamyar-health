-- V19: processing lifecycle of the JaaS webhook inbox (P2-02).
--
-- V18 could only say PENDING, PROCESSED, FAILED or IGNORED, and it forced every non-PENDING row to
-- carry `processed_at`. Safe claiming needs one more state: PROCESSING, owned by exactly one worker
-- through `claim_token`, with the moment it was taken in `claimed_at`. A worker that dies leaves the
-- row in PROCESSING; the claim lease turns a stale row back into PENDING, or into FAILED when its
-- attempt budget is gone.
--
-- `next_attempt_at` is the earliest moment a PENDING row may be claimed again; NULL means "now".
-- The attempt count already exists (`attempts`) and is incremented at claim time, so a crash also
-- spends an attempt and a poisoned event cannot loop forever.
--
-- No event value is copied, derived or deleted: the row keeps the signed body exactly as stored by
-- V18, and processing only moves the status columns.

ALTER TABLE jaas_webhook_events DROP CONSTRAINT ck_jaas_events_status;
ALTER TABLE jaas_webhook_events ADD CONSTRAINT ck_jaas_events_status
    CHECK (status IN ('PENDING', 'PROCESSING', 'PROCESSED', 'FAILED', 'IGNORED'));

-- PROCESSING has not finished, so it must not carry a processed moment, like PENDING.
ALTER TABLE jaas_webhook_events DROP CONSTRAINT ck_jaas_events_processed;
ALTER TABLE jaas_webhook_events ADD CONSTRAINT ck_jaas_events_processed
    CHECK ((status IN ('PENDING', 'PROCESSING')) = (processed_at IS NULL));

ALTER TABLE jaas_webhook_events ADD COLUMN claim_token    VARCHAR(64);
ALTER TABLE jaas_webhook_events ADD COLUMN claimed_at     TIMESTAMPTZ;
ALTER TABLE jaas_webhook_events ADD COLUMN next_attempt_at TIMESTAMPTZ;

-- One worker owns one PROCESSING row: a token exists exactly while the row is in progress.
ALTER TABLE jaas_webhook_events ADD CONSTRAINT ck_jaas_events_claim
    CHECK ((status = 'PROCESSING') = (claim_token IS NOT NULL));

-- Replaces V18's ix_jaas_events_pending. The work list is ordered by the JaaS event timestamp, not
-- by insertion order, because delivery order is not guaranteed.
DROP INDEX ix_jaas_events_pending;
CREATE INDEX ix_jaas_events_due ON jaas_webhook_events (event_ts, id) WHERE status = 'PENDING';
-- Finding the claims of a crashed worker.
CREATE INDEX ix_jaas_events_claim ON jaas_webhook_events (claimed_at) WHERE status = 'PROCESSING';
