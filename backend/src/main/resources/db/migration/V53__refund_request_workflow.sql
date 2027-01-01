-- Explicit refund request workflow around the existing refund outbox.
-- Legacy cancellation refunds keep cancellation_id and their existing behavior.
-- New reviewed refund requests link refund_transactions.refund_request_id instead.

CREATE TABLE refund_requests (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id          BIGINT        NOT NULL REFERENCES payments (id) ON DELETE RESTRICT,
    appointment_id      BIGINT        REFERENCES appointments (id) ON DELETE RESTRICT,
    requester_user_id   BIGINT        NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    amount              NUMERIC(19,2) NOT NULL,
    currency            VARCHAR(3)    NOT NULL DEFAULT 'IRT',
    reason              VARCHAR(500)  NOT NULL,
    status              VARCHAR(24)   NOT NULL DEFAULT 'PENDING_REVIEW',
    idempotency_key     VARCHAR(80)   NOT NULL,
    reviewer_user_id    BIGINT        REFERENCES users (id) ON DELETE RESTRICT,
    decision_reason     VARCHAR(500),
    decided_at          TIMESTAMPTZ,
    execution_mode      VARCHAR(12),
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    completed_at        TIMESTAMPTZ,
    CONSTRAINT ck_refund_requests_amount CHECK (amount > 0.00),
    CONSTRAINT ck_refund_requests_currency CHECK (currency = 'IRT'),
    CONSTRAINT ck_refund_requests_reason CHECK (length(trim(reason)) > 0),
    CONSTRAINT ck_refund_requests_status CHECK (status IN (
        'PENDING_REVIEW', 'APPROVED', 'PROCESSING', 'SUCCEEDED',
        'FAILED', 'EXHAUSTED', 'MANUAL_PROCESSING', 'REJECTED'
    )),
    CONSTRAINT ck_refund_requests_execution_mode CHECK (
        execution_mode IS NULL OR execution_mode IN ('SIMULATED', 'WALLET', 'MANUAL')
    ),
    CONSTRAINT ck_refund_requests_decision CHECK (
        (status = 'PENDING_REVIEW' AND reviewer_user_id IS NULL
            AND decision_reason IS NULL AND decided_at IS NULL)
        OR (status <> 'PENDING_REVIEW' AND reviewer_user_id IS NOT NULL
            AND decision_reason IS NOT NULL AND decided_at IS NOT NULL)
    ),
    CONSTRAINT uq_refund_requests_idempotency UNIQUE (requester_user_id, idempotency_key)
);

CREATE INDEX ix_refund_requests_requester_created
    ON refund_requests (requester_user_id, created_at DESC, id DESC);
CREATE INDEX ix_refund_requests_status_created
    ON refund_requests (status, created_at DESC, id DESC);
CREATE INDEX ix_refund_requests_payment_created
    ON refund_requests (payment_id, created_at DESC, id DESC);

-- Only one unresolved refund request may exist for the same payment.
CREATE UNIQUE INDEX uq_refund_requests_open_payment
    ON refund_requests (payment_id)
    WHERE status IN ('PENDING_REVIEW', 'APPROVED', 'PROCESSING', 'FAILED',
                     'EXHAUSTED', 'MANUAL_PROCESSING');

CREATE TABLE refund_request_events (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    refund_request_id   BIGINT        NOT NULL REFERENCES refund_requests (id) ON DELETE RESTRICT,
    from_status         VARCHAR(24),
    to_status           VARCHAR(24)   NOT NULL,
    actor_user_id       BIGINT        REFERENCES users (id) ON DELETE RESTRICT,
    actor_label         VARCHAR(80)   NOT NULL,
    reason              VARCHAR(500),
    metadata            TEXT          NOT NULL DEFAULT '{}',
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_refund_request_events_from_status CHECK (
        from_status IS NULL OR from_status IN (
            'PENDING_REVIEW', 'APPROVED', 'PROCESSING', 'SUCCEEDED',
            'FAILED', 'EXHAUSTED', 'MANUAL_PROCESSING', 'REJECTED'
        )
    ),
    CONSTRAINT ck_refund_request_events_to_status CHECK (to_status IN (
        'PENDING_REVIEW', 'APPROVED', 'PROCESSING', 'SUCCEEDED',
        'FAILED', 'EXHAUSTED', 'MANUAL_PROCESSING', 'REJECTED'
    )),
    CONSTRAINT ck_refund_request_events_actor_label CHECK (
        actor_label = 'SYSTEM' OR actor_label ~ '^(PATIENT|DOCTOR|ADMIN):[0-9]+$'
    )
);

CREATE INDEX ix_refund_request_events_request
    ON refund_request_events (refund_request_id, created_at, id);

CREATE TRIGGER trg_refund_request_events_append_only
    BEFORE UPDATE OR DELETE ON refund_request_events
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_reject_financial_history_mutation();

ALTER TABLE refund_transactions
    ALTER COLUMN cancellation_id DROP NOT NULL,
    ADD COLUMN refund_request_id BIGINT REFERENCES refund_requests (id) ON DELETE RESTRICT,
    ADD CONSTRAINT uq_refund_transaction_request UNIQUE (refund_request_id),
    ADD CONSTRAINT ck_refund_transaction_source CHECK (
        (cancellation_id IS NOT NULL AND refund_request_id IS NULL)
        OR (cancellation_id IS NULL AND refund_request_id IS NOT NULL)
    ),
    DROP CONSTRAINT ck_refund_execution_mode,
    ADD CONSTRAINT ck_refund_execution_mode
        CHECK (execution_mode IN ('SIMULATED', 'WALLET', 'MANUAL'));
