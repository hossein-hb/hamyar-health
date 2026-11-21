-- Phase 4: a contact can stop every message without an account. Each verification email carries a
-- fresh opt-out token; only its SHA-256 is stored, and it is unique so a token identifies one
-- contact.

ALTER TABLE family_contacts ADD COLUMN opt_out_token_hash VARCHAR(64);
ALTER TABLE family_contacts ADD CONSTRAINT uq_family_contact_opt_out_token
    UNIQUE (opt_out_token_hash);

-- Messages already queued for a revoked contact must not be delivered; the dispatch service reads
-- this state, the index keeps the per-user lookup cheap.
CREATE INDEX ix_family_contacts_verification_owner
    ON family_contacts (user_id, verification_status);
