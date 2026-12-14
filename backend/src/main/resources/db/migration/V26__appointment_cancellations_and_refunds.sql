-- Forward-only cancellation, refund and recoverable refund-outbox extension.
-- Existing payments and historical appointments are retained without invented prices,
-- cancellation policies, refunds or ledger entries.

ALTER TABLE payments
    ALTER COLUMN status TYPE VARCHAR(20),
    ADD COLUMN amount_refunded NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN refund_reserved_amount NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    ADD CONSTRAINT ck_payments_refunds_nonnegative
        CHECK (amount_refunded >= 0.00 AND refund_reserved_amount >= 0.00),
    ADD CONSTRAINT ck_payments_refunds_within_collection
        CHECK (amount_refunded + refund_reserved_amount <= amount);

CREATE TABLE cancellation_policies (
    id                           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    version                      BIGINT       NOT NULL UNIQUE,
    active                       BOOLEAN      NOT NULL DEFAULT FALSE,
    hamyar_penalty_share_rate    NUMERIC(5,2) NOT NULL DEFAULT 30.00,
    doctor_penalty_share_rate    NUMERIC(5,2) NOT NULL DEFAULT 70.00,
    created_by                   BIGINT       NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    created_at                   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_cancellation_share_rates CHECK (
        hamyar_penalty_share_rate >= 0.00 AND doctor_penalty_share_rate >= 0.00
        AND hamyar_penalty_share_rate + doctor_penalty_share_rate = 100.00)
);
CREATE UNIQUE INDEX uq_cancellation_policy_active
    ON cancellation_policies (active) WHERE active;

CREATE TABLE cancellation_policy_rules (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    policy_id             BIGINT       NOT NULL REFERENCES cancellation_policies (id) ON DELETE RESTRICT,
    actor_type            VARCHAR(10)  NOT NULL,
    minimum_minutes_before INTEGER     NOT NULL,
    penalty_rate          NUMERIC(5,2) NOT NULL,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_cancellation_rule_actor CHECK (actor_type IN ('PATIENT', 'DOCTOR')),
    CONSTRAINT ck_cancellation_rule_minutes CHECK (minimum_minutes_before >= 0),
    CONSTRAINT ck_cancellation_rule_rate CHECK (penalty_rate >= 0.00 AND penalty_rate <= 100.00),
    CONSTRAINT uq_cancellation_policy_rule UNIQUE (policy_id, actor_type, minimum_minutes_before)
);
CREATE INDEX ix_cancellation_policy_rules ON cancellation_policy_rules
    (policy_id, actor_type, minimum_minutes_before DESC);

CREATE TABLE appointment_cancellations (
    id                         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    appointment_id             BIGINT       NOT NULL UNIQUE REFERENCES appointments (id) ON DELETE RESTRICT,
    payment_id                 BIGINT       REFERENCES payments (id) ON DELETE RESTRICT,
    actor_type                 VARCHAR(10)  NOT NULL,
    actor_user_id              BIGINT       REFERENCES users (id) ON DELETE RESTRICT,
    policy_id                  BIGINT       REFERENCES cancellation_policies (id) ON DELETE RESTRICT,
    policy_version             BIGINT,
    selected_rule_minutes      INTEGER,
    patient_penalty_rate       NUMERIC(5,2),
    patient_penalty_amount     NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    doctor_penalty_rate        NUMERIC(5,2),
    doctor_penalty_amount      NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    hamyar_share_rate          NUMERIC(5,2) NOT NULL DEFAULT 30.00,
    doctor_share_rate          NUMERIC(5,2) NOT NULL DEFAULT 70.00,
    hamyar_penalty_amount      NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    doctor_penalty_share_amount NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    refundable_amount          NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    exempted                   BOOLEAN      NOT NULL DEFAULT FALSE,
    exemption_reason           VARCHAR(500),
    approved_by_admin_user_id  BIGINT       REFERENCES users (id) ON DELETE RESTRICT,
    exempted_at                TIMESTAMPTZ,
    currency                   VARCHAR(3)    NOT NULL DEFAULT 'IRT',
    reason                     VARCHAR(500),
    created_at                 TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_appointment_cancellation_actor CHECK (actor_type IN ('PATIENT', 'DOCTOR', 'SYSTEM')),
    CONSTRAINT ck_appointment_cancellation_policy_snapshot CHECK (
        (policy_id IS NULL AND policy_version IS NULL)
        OR (policy_id IS NOT NULL AND policy_version IS NOT NULL)),
    CONSTRAINT ck_appointment_cancellation_rates CHECK (
        (patient_penalty_rate IS NULL OR (patient_penalty_rate >= 0.00 AND patient_penalty_rate <= 100.00))
        AND (doctor_penalty_rate IS NULL OR (doctor_penalty_rate >= 0.00 AND doctor_penalty_rate <= 100.00))
        AND hamyar_share_rate >= 0.00 AND doctor_share_rate >= 0.00
        AND hamyar_share_rate + doctor_share_rate = 100.00),
    CONSTRAINT ck_appointment_cancellation_amounts CHECK (
        patient_penalty_amount >= 0.00 AND doctor_penalty_amount >= 0.00
        AND hamyar_penalty_amount >= 0.00 AND doctor_penalty_share_amount >= 0.00
        AND refundable_amount >= 0.00
        AND patient_penalty_amount = hamyar_penalty_amount + doctor_penalty_share_amount),
    CONSTRAINT ck_appointment_cancellation_currency CHECK (currency = 'IRT'),
    CONSTRAINT ck_system_cancellation_no_penalty CHECK (
        actor_type <> 'SYSTEM' OR (patient_penalty_amount = 0.00 AND doctor_penalty_amount = 0.00)),
    CONSTRAINT ck_cancellation_exemption CHECK (
        (exempted = FALSE AND exemption_reason IS NULL AND approved_by_admin_user_id IS NULL AND exempted_at IS NULL)
        OR (exempted = TRUE AND actor_type = 'DOCTOR' AND exemption_reason IS NOT NULL
            AND length(trim(exemption_reason)) > 0 AND approved_by_admin_user_id IS NOT NULL
            AND exempted_at IS NOT NULL AND doctor_penalty_amount = 0.00))
);
CREATE INDEX ix_cancellations_payment ON appointment_cancellations (payment_id, created_at DESC)
    WHERE payment_id IS NOT NULL;
CREATE INDEX ix_cancellations_actor ON appointment_cancellations (actor_type, created_at DESC);

-- A refund row is also the durable outbox item. Attempts are claimed briefly, then the
-- provider call runs outside a database transaction; completion/failure is persisted later.
CREATE TABLE refund_transactions (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id          BIGINT        NOT NULL REFERENCES payments (id) ON DELETE RESTRICT,
    cancellation_id     BIGINT        NOT NULL REFERENCES appointment_cancellations (id) ON DELETE RESTRICT,
    amount              NUMERIC(19,2) NOT NULL,
    currency            VARCHAR(3)    NOT NULL DEFAULT 'IRT',
    idempotency_key     VARCHAR(80)   NOT NULL UNIQUE,
    status              VARCHAR(12)   NOT NULL DEFAULT 'PENDING',
    execution_mode      VARCHAR(12)   NOT NULL DEFAULT 'SIMULATED',
    attempt_count       INTEGER       NOT NULL DEFAULT 0,
    next_attempt_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    claimed_at          TIMESTAMPTZ,
    gateway_reference   VARCHAR(120),
    failure_code        VARCHAR(80),
    failure_message     VARCHAR(500),
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    completed_at        TIMESTAMPTZ,
    CONSTRAINT ck_refund_amount CHECK (amount > 0.00),
    CONSTRAINT ck_refund_currency CHECK (currency = 'IRT'),
    CONSTRAINT ck_refund_status CHECK (status IN ('PENDING', 'PROCESSING', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT ck_refund_execution_mode CHECK (execution_mode = 'SIMULATED'),
    CONSTRAINT ck_refund_attempt_count CHECK (attempt_count >= 0),
    CONSTRAINT uq_refund_once_per_cancellation UNIQUE (cancellation_id)
);
CREATE INDEX ix_refund_outbox_due ON refund_transactions (status, next_attempt_at, id)
    WHERE status IN ('PENDING', 'FAILED');
CREATE INDEX ix_refund_payment_history ON refund_transactions (payment_id, created_at DESC, id DESC);

-- Policy terms and cancellation decisions are historical records; future changes use new versions.
CREATE TRIGGER trg_cancellation_policy_rules_append_only
    BEFORE UPDATE OR DELETE ON cancellation_policy_rules
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_reject_financial_history_mutation();
CREATE TRIGGER trg_appointment_cancellations_append_only
    BEFORE UPDATE OR DELETE ON appointment_cancellations
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_reject_financial_history_mutation();
