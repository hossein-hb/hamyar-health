-- V22: participant connections of a JaaS meeting (P2-04).
--
-- One row is one connection of one participant in one meeting session. The row is attached to the
-- virtual session that P2-03 bound the event to, so no second room or appointment mapping exists.
--
-- Connection identity is the pair of identifiers JaaS puts in `data`, plus the meeting session and
-- the visit:
--   * `participantJid` is the participant's XMPP jid, which addresses one client connection;
--   * `participantId` is the first part of that jid; it is short, so it is stored but never used
--     alone as the key (two different connections can share those characters);
--   * `sessionId` is the JaaS meeting session, so a later meeting in the same room starts new rows.
-- `data.id` is the `userId` of the JWT. It is deliberately not stored: it identifies a person, not a
-- connection, and this task adds no user identity and no user_id column.
--
-- `joined_at` and `left_at` are event timestamps in Unix milliseconds, converted to an instant. Both
-- are nullable on purpose: a LEAVE that arrives before its JOIN must not invent a join time, and a
-- JOIN that arrives after a later LEAVE must fill only the join. `ck_jaas_connections_edge` requires
-- at least one edge, so a row is never empty.
--
-- No email, display name, avatar, JWT, recording link or attendance total is stored here.

CREATE TABLE jaas_participant_connections (
    id                 BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    virtual_session_id BIGINT       NOT NULL,
    jaas_session_id    VARCHAR(100) NOT NULL,   -- top-level `sessionId` of the event
    participant_id     VARCHAR(100) NOT NULL,   -- `data.participantId`
    participant_jid    VARCHAR(255) NOT NULL,   -- `data.participantJid`
    joined_at          TIMESTAMPTZ,             -- `timestamp` of PARTICIPANT_JOINED
    left_at            TIMESTAMPTZ,             -- `timestamp` of PARTICIPANT_LEFT
    disconnect_reason  VARCHAR(50),             -- `data.disconnectReason`, when JaaS sent one
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- One row per connection: a duplicate JOIN or a repeated LEAVE updates it, never clones it.
    CONSTRAINT uq_jaas_connections_identity UNIQUE
        (virtual_session_id, jaas_session_id, participant_id, participant_jid),
    CONSTRAINT fk_jaas_connections_session FOREIGN KEY (virtual_session_id)
        REFERENCES virtual_sessions (id) ON DELETE CASCADE,
    -- A row exists because at least one edge of the connection was delivered.
    CONSTRAINT ck_jaas_connections_edge CHECK (joined_at IS NOT NULL OR left_at IS NOT NULL),
    CONSTRAINT ck_jaas_connections_keys CHECK (
        length(btrim(jaas_session_id)) > 0
        AND length(btrim(participant_id)) > 0
        AND length(btrim(participant_jid)) > 0
    )
);

-- Attendance queries of the later task: all connections of one visit, earliest join first.
CREATE INDEX ix_jaas_connections_session ON jaas_participant_connections
    (virtual_session_id, joined_at);
