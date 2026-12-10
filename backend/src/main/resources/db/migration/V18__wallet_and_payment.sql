-- Wallet balances are stored in Toman (IRT), with an immutable transaction ledger.
-- These tables are a migration artifact; Flyway is not currently enabled by the application.

CREATE TABLE wallets (
    id         BIGINT        GENERATED ALWAYS AS IDENTITY,
    user_id    BIGINT        NOT NULL,
    balance    NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT pk_wallets PRIMARY KEY (id),
    CONSTRAINT uq_wallets_user UNIQUE (user_id),
    CONSTRAINT fk_wallets_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_wallets_balance_nonnegative CHECK (balance >= 0.00)
);

CREATE TABLE wallet_transactions (
    id            BIGINT        GENERATED ALWAYS AS IDENTITY,
    wallet_id     BIGINT        NOT NULL,
    type          VARCHAR(10)   NOT NULL,
    amount        NUMERIC(19,2) NOT NULL,
    balance_after NUMERIC(19,2) NOT NULL,
    reference_type VARCHAR(40)  NOT NULL,
    reference_id  BIGINT        NOT NULL,
    description   VARCHAR(500),
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT pk_wallet_transactions PRIMARY KEY (id),
    CONSTRAINT fk_wallet_transactions_wallet FOREIGN KEY (wallet_id)
        REFERENCES wallets (id) ON DELETE RESTRICT,
    CONSTRAINT ck_wallet_transactions_type CHECK (type IN ('CREDIT', 'DEBIT')),
    CONSTRAINT ck_wallet_transactions_amount CHECK (amount > 0.00),
    CONSTRAINT ck_wallet_transactions_balance CHECK (balance_after >= 0.00),
    CONSTRAINT ck_wallet_transactions_reference CHECK (length(btrim(reference_type)) > 0),
    CONSTRAINT uq_wallet_transactions_reference UNIQUE (reference_type, reference_id, type)
);
CREATE INDEX ix_wallet_transactions_wallet_created
    ON wallet_transactions (wallet_id, created_at DESC, id DESC);
CREATE INDEX ix_wallet_transactions_reference
    ON wallet_transactions (reference_type, reference_id);

CREATE TABLE payments (
    id                  BIGINT        GENERATED ALWAYS AS IDENTITY,
    user_id             BIGINT        NOT NULL,
    amount              NUMERIC(19,2) NOT NULL,
    currency            VARCHAR(3)    NOT NULL DEFAULT 'IRT',
    status              VARCHAR(10)   NOT NULL DEFAULT 'PENDING',
    gateway             VARCHAR(40)   NOT NULL,
    gateway_reference   VARCHAR(120),
    authority           VARCHAR(120),
    callback_url        VARCHAR(500),
    description         VARCHAR(500),
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    paid_at             TIMESTAMPTZ,
    approved_by_user_id BIGINT,
    rejection_reason    VARCHAR(500),
    CONSTRAINT pk_payments PRIMARY KEY (id),
    CONSTRAINT fk_payments_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_payments_approved_by FOREIGN KEY (approved_by_user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_payments_amount CHECK (amount > 0.00),
    CONSTRAINT ck_payments_currency CHECK (currency = 'IRT'),
    CONSTRAINT ck_payments_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELED', 'EXPIRED')),
    CONSTRAINT ck_payments_gateway CHECK (length(btrim(gateway)) > 0),
    CONSTRAINT ck_payments_approved_paid_at CHECK (
        (status = 'APPROVED' AND paid_at IS NOT NULL)
        OR (status <> 'APPROVED' AND paid_at IS NULL)
    ),
    CONSTRAINT ck_payments_rejected_reason CHECK (
        status <> 'REJECTED' OR rejection_reason IS NOT NULL
    ),
    CONSTRAINT uq_payments_authority UNIQUE (authority)
);
CREATE UNIQUE INDEX uq_payments_gateway_reference
    ON payments (gateway, gateway_reference)
    WHERE gateway_reference IS NOT NULL;
CREATE INDEX ix_payments_user_created
    ON payments (user_id, created_at DESC, id DESC);
CREATE INDEX ix_payments_status_created
    ON payments (status, created_at DESC, id DESC);

CREATE TABLE payment_logs (
    id         BIGINT       GENERATED ALWAYS AS IDENTITY,
    payment_id BIGINT       NOT NULL,
    event      VARCHAR(24)  NOT NULL,
    actor      VARCHAR(80)  NOT NULL,
    message    VARCHAR(500),
    metadata   TEXT         NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_payment_logs PRIMARY KEY (id),
    CONSTRAINT fk_payment_logs_payment FOREIGN KEY (payment_id)
        REFERENCES payments (id) ON DELETE RESTRICT,
    CONSTRAINT ck_payment_logs_event CHECK (event IN (
        'INITIATED', 'CALLBACK_RECEIVED', 'VERIFIED', 'APPROVED',
        'REJECTED', 'CANCELED', 'EXPIRED'
    )),
    CONSTRAINT ck_payment_logs_actor CHECK (
        actor = 'SYSTEM' OR actor ~ '^(PATIENT|DOCTOR|ADMIN):[0-9]+$'
    )
);
CREATE INDEX ix_payment_logs_payment_created
    ON payment_logs (payment_id, created_at, id);
CREATE INDEX ix_payment_logs_event_created
    ON payment_logs (event, created_at DESC);
