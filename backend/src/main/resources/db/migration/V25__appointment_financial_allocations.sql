-- Forward-only appointment pricing and allocation extension.
-- Existing appointments remain unpriced and existing payments remain wallet top-ups.

ALTER TABLE doctors
    ADD COLUMN fee_in_person NUMERIC(19,2),
    ADD COLUMN fee_virtual NUMERIC(19,2);
ALTER TABLE doctors ADD CONSTRAINT ck_doctors_fee_in_person
    CHECK (fee_in_person IS NULL OR fee_in_person > 0.00);
ALTER TABLE doctors ADD CONSTRAINT ck_doctors_fee_virtual
    CHECK (fee_virtual IS NULL OR fee_virtual > 0.00);

ALTER TABLE appointments
    ADD COLUMN price_amount NUMERIC(19,2),
    ADD COLUMN price_currency VARCHAR(3) NOT NULL DEFAULT 'IRT';
ALTER TABLE appointments ADD CONSTRAINT ck_appointments_price
    CHECK (price_amount IS NULL OR price_amount > 0.00);
ALTER TABLE appointments ADD CONSTRAINT ck_appointments_price_currency
    CHECK (price_currency = 'IRT');

CREATE TABLE commission_policies (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    version    BIGINT      NOT NULL UNIQUE,
    rate       NUMERIC(5,2) NOT NULL,
    active     BOOLEAN     NOT NULL DEFAULT FALSE,
    created_by BIGINT      NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_commission_policy_rate CHECK (rate >= 0.00 AND rate < 100.00)
);
CREATE UNIQUE INDEX uq_commission_policy_active ON commission_policies (active) WHERE active;

ALTER TABLE payments
    ADD COLUMN purpose VARCHAR(20) NOT NULL DEFAULT 'WALLET_TOP_UP',
    ADD COLUMN appointment_id BIGINT,
    ADD COLUMN doctor_id BIGINT,
    ADD COLUMN commission_policy_id BIGINT,
    ADD COLUMN commission_rate NUMERIC(5,2),
    ADD COLUMN doctor_allocation_amount NUMERIC(19,2),
    ADD COLUMN hamyar_commission_amount NUMERIC(19,2);
ALTER TABLE payments
    ADD CONSTRAINT fk_payments_appointment FOREIGN KEY (appointment_id)
        REFERENCES appointments (id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_payments_doctor FOREIGN KEY (doctor_id)
        REFERENCES doctors (id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_payments_commission_policy FOREIGN KEY (commission_policy_id)
        REFERENCES commission_policies (id) ON DELETE RESTRICT,
    ADD CONSTRAINT ck_payments_purpose CHECK (purpose IN ('WALLET_TOP_UP', 'APPOINTMENT')),
    ADD CONSTRAINT ck_payments_purpose_fields CHECK (
        (purpose = 'WALLET_TOP_UP' AND appointment_id IS NULL AND doctor_id IS NULL
            AND commission_policy_id IS NULL AND commission_rate IS NULL
            AND doctor_allocation_amount IS NULL AND hamyar_commission_amount IS NULL)
        OR
        (purpose = 'APPOINTMENT' AND appointment_id IS NOT NULL AND doctor_id IS NOT NULL
            AND commission_policy_id IS NOT NULL AND commission_rate IS NOT NULL
            AND doctor_allocation_amount IS NOT NULL AND hamyar_commission_amount IS NOT NULL
            AND amount = doctor_allocation_amount + hamyar_commission_amount
            AND commission_rate >= 0.00 AND commission_rate < 100.00
            AND doctor_allocation_amount > 0.00 AND hamyar_commission_amount >= 0.00)
    );
CREATE UNIQUE INDEX uq_payments_approved_appointment
    ON payments (appointment_id)
    WHERE purpose = 'APPOINTMENT' AND status = 'APPROVED';
CREATE INDEX ix_payments_appointment ON payments (appointment_id, created_at DESC)
    WHERE appointment_id IS NOT NULL;

CREATE TABLE payment_allocations (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id            BIGINT       NOT NULL REFERENCES payments (id) ON DELETE RESTRICT,
    appointment_id        BIGINT       NOT NULL REFERENCES appointments (id) ON DELETE RESTRICT,
    doctor_id             BIGINT       NOT NULL REFERENCES doctors (id) ON DELETE RESTRICT,
    commission_policy_id  BIGINT       NOT NULL REFERENCES commission_policies (id) ON DELETE RESTRICT,
    allocation_type       VARCHAR(24)  NOT NULL,
    rate                  NUMERIC(5,2) NOT NULL,
    amount                NUMERIC(19,2) NOT NULL,
    currency              VARCHAR(3)   NOT NULL DEFAULT 'IRT',
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_payment_allocations_type
        CHECK (allocation_type IN ('DOCTOR_EARNING', 'HAMYAR_COMMISSION')),
    CONSTRAINT ck_payment_allocations_rate CHECK (rate >= 0.00 AND rate <= 100.00),
    CONSTRAINT ck_payment_allocations_amount CHECK (amount >= 0.00),
    CONSTRAINT ck_payment_allocations_currency CHECK (currency = 'IRT'),
    CONSTRAINT uq_payment_allocations_payment_type UNIQUE (payment_id, allocation_type)
);
CREATE INDEX ix_payment_allocations_appointment ON payment_allocations (appointment_id, created_at DESC);
CREATE INDEX ix_payment_allocations_doctor ON payment_allocations (doctor_id, created_at DESC);

CREATE TABLE doctor_financial_accounts (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    doctor_id          BIGINT        NOT NULL UNIQUE REFERENCES doctors (id) ON DELETE RESTRICT,
    available_balance  NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    outstanding_debt   NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    currency           VARCHAR(3)    NOT NULL DEFAULT 'IRT',
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_doctor_financial_balance CHECK (available_balance >= 0.00),
    CONSTRAINT ck_doctor_financial_debt CHECK (outstanding_debt >= 0.00),
    CONSTRAINT ck_doctor_financial_currency CHECK (currency = 'IRT')
);

CREATE TABLE doctor_financial_transactions (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id             BIGINT        NOT NULL REFERENCES doctor_financial_accounts (id) ON DELETE RESTRICT,
    payment_id             BIGINT        REFERENCES payments (id) ON DELETE RESTRICT,
    appointment_id         BIGINT        REFERENCES appointments (id) ON DELETE RESTRICT,
    transaction_type       VARCHAR(32)   NOT NULL,
    amount                 NUMERIC(19,2) NOT NULL,
    available_balance_after NUMERIC(19,2) NOT NULL,
    outstanding_debt_after NUMERIC(19,2) NOT NULL,
    currency               VARCHAR(3)    NOT NULL DEFAULT 'IRT',
    reference_type         VARCHAR(40)   NOT NULL,
    reference_id           BIGINT        NOT NULL,
    execution_mode         VARCHAR(12)   NOT NULL DEFAULT 'SIMULATED',
    created_at             TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_doctor_financial_type CHECK (transaction_type IN (
        'APPOINTMENT_EARNING', 'CANCELLATION_COMPENSATION', 'CANCELLATION_PENALTY',
        'DEBT_CREATED', 'DEBT_REPAID', 'EARNING_REVERSAL')),
    CONSTRAINT ck_doctor_financial_amount CHECK (amount > 0.00),
    CONSTRAINT ck_doctor_financial_balances CHECK (
        available_balance_after >= 0.00 AND outstanding_debt_after >= 0.00),
    CONSTRAINT ck_doctor_financial_mode CHECK (execution_mode = 'SIMULATED'),
    CONSTRAINT ck_doctor_transaction_currency CHECK (currency = 'IRT'),
    CONSTRAINT uq_doctor_financial_reference UNIQUE
        (reference_type, reference_id, transaction_type)
);
CREATE INDEX ix_doctor_financial_history ON doctor_financial_transactions (account_id, created_at DESC, id DESC);

CREATE TABLE platform_financial_accounts (
    id         SMALLINT PRIMARY KEY CHECK (id = 1),
    name       VARCHAR(30) NOT NULL UNIQUE CHECK (name = 'HAMYAR'),
    balance    NUMERIC(19,2) NOT NULL DEFAULT 0.00 CHECK (balance >= 0.00),
    currency   VARCHAR(3) NOT NULL DEFAULT 'IRT' CHECK (currency = 'IRT'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
INSERT INTO platform_financial_accounts (id, name) VALUES (1, 'HAMYAR');

CREATE TABLE platform_financial_transactions (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id       SMALLINT     NOT NULL DEFAULT 1 REFERENCES platform_financial_accounts (id) ON DELETE RESTRICT,
    payment_id       BIGINT       REFERENCES payments (id) ON DELETE RESTRICT,
    appointment_id   BIGINT       REFERENCES appointments (id) ON DELETE RESTRICT,
    transaction_type VARCHAR(32)  NOT NULL,
    amount           NUMERIC(19,2) NOT NULL,
    balance_after    NUMERIC(19,2) NOT NULL,
    currency         VARCHAR(3)  NOT NULL DEFAULT 'IRT',
    reference_type   VARCHAR(40)  NOT NULL,
    reference_id     BIGINT       NOT NULL,
    execution_mode   VARCHAR(12)  NOT NULL DEFAULT 'SIMULATED',
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_platform_financial_type CHECK (transaction_type IN (
        'APPOINTMENT_COMMISSION', 'CANCELLATION_PENALTY', 'DOCTOR_CANCELLATION_PENALTY',
        'REFUND_REVERSAL', 'COMMISSION_REVERSAL')),
    CONSTRAINT ck_platform_financial_amount CHECK (amount > 0.00),
    CONSTRAINT ck_platform_financial_balance CHECK (balance_after >= 0.00),
    CONSTRAINT ck_platform_financial_mode CHECK (execution_mode = 'SIMULATED'),
    CONSTRAINT ck_platform_transaction_currency CHECK (currency = 'IRT'),
    CONSTRAINT uq_platform_financial_reference UNIQUE
        (reference_type, reference_id, transaction_type)
);
CREATE INDEX ix_platform_financial_history ON platform_financial_transactions (created_at DESC, id DESC);

-- Ledger and allocation records are append-only; corrections use compensating rows.
CREATE FUNCTION fn_hamyar_reject_financial_history_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Financial history is append-only; create a compensating entry instead';
    RETURN NULL;
END;
$$;
CREATE TRIGGER trg_payment_allocations_append_only
    BEFORE UPDATE OR DELETE ON payment_allocations
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_reject_financial_history_mutation();
CREATE TRIGGER trg_doctor_financial_transactions_append_only
    BEFORE UPDATE OR DELETE ON doctor_financial_transactions
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_reject_financial_history_mutation();
CREATE TRIGGER trg_platform_financial_transactions_append_only
    BEFORE UPDATE OR DELETE ON platform_financial_transactions
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_reject_financial_history_mutation();
