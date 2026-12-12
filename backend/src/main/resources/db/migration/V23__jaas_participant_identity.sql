-- V23: verified Hamyar identity of a JaaS participant connection (P2-06).
--
-- `data.id` of a participant event is documented as "the participant's userId from the JWT
-- payload". That token is signed with this installation's private key (`JaasTokenIssuer`), and JaaS
-- verifies it before the participant joins, so the value is not chosen by the browser. It is still
-- not trusted on its own: the row is filled only when the value equals the doctor or the patient of
-- the appointment that the bound virtual session belongs to, and the role comes from that
-- comparison. A value that matches neither stays unresolved.
--
-- Both columns are NULL together or set together. NULL means "unresolved": an event without a
-- usable id, an id of somebody who is not a party of this appointment, or a row written before this
-- migration. No historical row is guessed into an identity, and no column is NOT NULL, because the
-- existing rows cannot satisfy that.
--
-- The role is the role of the participant in this appointment, not the account role of the user:
-- the same user can be the doctor of one visit and the patient of another.

ALTER TABLE jaas_participant_connections ADD COLUMN participant_user_id BIGINT;
ALTER TABLE jaas_participant_connections ADD COLUMN participant_role VARCHAR(10);

ALTER TABLE jaas_participant_connections ADD CONSTRAINT fk_jaas_connections_user
    FOREIGN KEY (participant_user_id) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE jaas_participant_connections ADD CONSTRAINT ck_jaas_connections_identity_pair CHECK (
    (participant_user_id IS NULL AND participant_role IS NULL)
    OR (participant_user_id IS NOT NULL AND participant_role IN ('DOCTOR', 'PATIENT'))
);
