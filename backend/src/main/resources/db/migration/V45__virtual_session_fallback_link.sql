-- V45: shared fallback link (Google Meet) on virtual visits.
--
-- A doctor creates the Google Meet meeting manually and registers its URL on the session; both
-- parties later read the same persisted URL. The link expires at the configured margin after the
-- appointment ends. Existing rows stay valid with both columns NULL.
--
-- The URL hostname policy (https scheme, exact host meet.google.com) is enforced in the
-- application layer. The database checks only shape and length, not the hostname.

ALTER TABLE virtual_sessions
    ADD COLUMN fallback_link_url VARCHAR(500),
    ADD COLUMN fallback_link_expires_at TIMESTAMPTZ;

ALTER TABLE virtual_sessions
    ADD CONSTRAINT ck_vsessions_fallback_link_pair CHECK (
        (fallback_link_url IS NULL AND fallback_link_expires_at IS NULL)
        OR (fallback_link_url IS NOT NULL AND fallback_link_expires_at IS NOT NULL)
    );

ALTER TABLE virtual_sessions
    ADD CONSTRAINT ck_vsessions_fallback_link_url CHECK (
        fallback_link_url IS NULL OR fallback_link_url ~ '^https://[^[:space:]]+$'
    );
