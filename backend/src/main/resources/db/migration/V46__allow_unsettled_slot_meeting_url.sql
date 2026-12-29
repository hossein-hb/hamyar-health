-- Self-hosted Jitsi rooms are settled during booking, not during slot creation.
-- Allow VIRTUAL and BOTH slots to stay unsettled with a NULL meeting_url until booking.
-- IN_PERSON rules and the HTTPS format of every non-null meeting_url stay unchanged.

ALTER TABLE availability_slots DROP CONSTRAINT ck_slots_type_details;

ALTER TABLE availability_slots ADD CONSTRAINT ck_slots_type_details CHECK (
    (session_type_code = 'IN_PERSON'
        AND location_address IS NOT NULL
        AND length(btrim(location_address)) > 0
        AND meeting_url IS NULL)
    OR
    (session_type_code = 'VIRTUAL'
        AND location_address IS NULL
        AND (meeting_url IS NULL OR meeting_url ~ '^https://[^[:space:]]+$'))
    OR
    (session_type_code = 'BOTH'
        AND location_address IS NOT NULL
        AND length(btrim(location_address)) > 0
        AND (meeting_url IS NULL OR meeting_url ~ '^https://[^[:space:]]+$'))
);
