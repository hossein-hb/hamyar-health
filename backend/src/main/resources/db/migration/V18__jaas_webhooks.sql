-- V18: durable inbox of the signed JaaS (Jitsi as a Service) webhook events.
--
-- JaaS delivers every event as a signed POST, retries anything that does not answer 2xx with an
-- exponential back-off, may deliver the same event more than once and does not guarantee order.
-- The endpoint therefore stores each verified event first and does nothing else with it: a later
-- task maps the stored rows to appointments and derives attendance. Keeping the raw payload here
-- is what makes that possible after the fact; the payload is never returned by an API.
--
-- `idempotency_key` is the documented `idempotencyKey`, a GUID string in every published example.
-- The official payload documents it as a string, not as a UUID column type, so it is stored as
-- text and the uniqueness of the delivery is enforced by the unique constraint below. That
-- constraint is the atomic mechanism that keeps concurrent duplicate deliveries to one row.
--
-- No participant-presence or room-binding table is created here, and `virtual_sessions` is not
-- touched: this task only receives and verifies events.

CREATE TABLE jaas_webhook_events (
    id              BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    idempotency_key VARCHAR(100) NOT NULL,
    customer_id     VARCHAR(100),
    event_type      VARCHAR(60)  NOT NULL,
    session_id      VARCHAR(100),
    event_ts        BIGINT       NOT NULL,      -- documented `timestamp`, Unix epoch milliseconds
    fqn             VARCHAR(400),               -- `<AppID>/<room name>`
    app_id          VARCHAR(200),
    room_name       VARCHAR(300),               -- room part of `fqn`
    raw_body        JSONB        NOT NULL,      -- private: never exposed by an API
    status          VARCHAR(15)  NOT NULL DEFAULT 'PENDING',
    attempts        INTEGER      NOT NULL DEFAULT 0,
    received_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    processed_at    TIMESTAMPTZ,
    error_code      VARCHAR(20),
    CONSTRAINT uq_jaas_events_idempotency UNIQUE (idempotency_key),
    CONSTRAINT ck_jaas_events_status CHECK (status IN ('PENDING', 'PROCESSED', 'FAILED', 'IGNORED')),
    CONSTRAINT ck_jaas_events_attempts CHECK (attempts >= 0),
    -- A processed row always carries its moment; a pending row never does.
    CONSTRAINT ck_jaas_events_processed CHECK ((status = 'PENDING') = (processed_at IS NULL)),
    CONSTRAINT ck_jaas_events_key CHECK (length(btrim(idempotency_key)) > 0),
    CONSTRAINT ck_jaas_events_type CHECK (length(btrim(event_type)) > 0)
);

-- The work list of the mapping task: oldest verified event that still needs processing.
CREATE INDEX ix_jaas_events_pending ON jaas_webhook_events (received_at) WHERE status = 'PENDING';
-- Rebuilding one meeting session from its delivered events.
CREATE INDEX ix_jaas_events_session ON jaas_webhook_events (session_id, event_ts)
    WHERE session_id IS NOT NULL;
-- Reception history of one event type.
CREATE INDEX ix_jaas_events_type_ts ON jaas_webhook_events (event_type, event_ts);
