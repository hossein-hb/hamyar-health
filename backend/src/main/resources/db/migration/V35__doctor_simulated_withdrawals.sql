-- Completed simulated withdrawals are immutable and linked to one doctor ledger debit.
ALTER TABLE doctor_financial_accounts
    ADD CONSTRAINT uq_doctor_financial_account_id_doctor UNIQUE (id, doctor_id);

CREATE TABLE doctor_withdrawals (
    id                       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    doctor_id                BIGINT        NOT NULL,
    account_id               BIGINT        NOT NULL,
    amount                   NUMERIC(19,2) NOT NULL,
    available_balance_before NUMERIC(19,2) NOT NULL,
    available_balance_after  NUMERIC(19,2) NOT NULL,
    outstanding_debt_before  NUMERIC(19,2) NOT NULL,
    outstanding_debt_after   NUMERIC(19,2) NOT NULL,
    currency                 VARCHAR(3)    NOT NULL DEFAULT 'IRT',
    status                   VARCHAR(16)   NOT NULL DEFAULT 'COMPLETED',
    execution_mode           VARCHAR(12)   NOT NULL DEFAULT 'SIMULATED',
    masked_card_number       VARCHAR(16)   NOT NULL,
    masked_iban              VARCHAR(26)   NOT NULL,
    idempotency_key          VARCHAR(80)   NOT NULL,
    created_at               TIMESTAMPTZ   NOT NULL DEFAULT now(),
    completed_at             TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_doctor_withdrawal_id_account UNIQUE (id, account_id),
    CONSTRAINT uq_doctor_withdrawal_idempotency UNIQUE (doctor_id, idempotency_key),
    CONSTRAINT fk_doctor_withdrawal_doctor FOREIGN KEY (doctor_id)
        REFERENCES doctors (id) ON DELETE RESTRICT,
    CONSTRAINT fk_doctor_withdrawal_account_doctor FOREIGN KEY (account_id, doctor_id)
        REFERENCES doctor_financial_accounts (id, doctor_id) ON DELETE RESTRICT,
    CONSTRAINT ck_doctor_withdrawal_amount CHECK (amount > 0.00),
    CONSTRAINT ck_doctor_withdrawal_snapshots CHECK (
        available_balance_before >= 0.00
        AND available_balance_after >= 0.00
        AND outstanding_debt_before >= 0.00
        AND outstanding_debt_after = outstanding_debt_before
        AND available_balance_after = available_balance_before - amount
        AND available_balance_before >= outstanding_debt_before + amount
        AND available_balance_after >= outstanding_debt_after
    ),
    CONSTRAINT ck_doctor_withdrawal_currency CHECK (currency = 'IRT'),
    CONSTRAINT ck_doctor_withdrawal_status CHECK (status = 'COMPLETED'),
    CONSTRAINT ck_doctor_withdrawal_mode CHECK (execution_mode = 'SIMULATED'),
    CONSTRAINT ck_doctor_withdrawal_masked_card CHECK (
        length(masked_card_number) = 16
        AND left(masked_card_number, 12) = repeat('*', 12)
        AND right(masked_card_number, 4) ~ '^[0-9]{4}$'
    ),
    CONSTRAINT ck_doctor_withdrawal_masked_iban CHECK (
        length(masked_iban) = 26
        AND left(masked_iban, 2) = 'IR'
        AND substring(masked_iban FROM 3 FOR 20) = repeat('*', 20)
        AND right(masked_iban, 4) ~ '^[0-9]{4}$'
    )
);
CREATE INDEX ix_doctor_withdrawal_history
    ON doctor_withdrawals (doctor_id, created_at DESC, id DESC);

ALTER TABLE doctor_financial_transactions
    ADD COLUMN withdrawal_id BIGINT;

ALTER TABLE doctor_financial_transactions
    ADD CONSTRAINT fk_doctor_financial_transaction_withdrawal_account
        FOREIGN KEY (withdrawal_id, account_id)
        REFERENCES doctor_withdrawals (id, account_id) ON DELETE RESTRICT,
    ADD CONSTRAINT uq_doctor_financial_transaction_withdrawal UNIQUE (withdrawal_id),
    ADD CONSTRAINT ck_doctor_financial_withdrawal_link CHECK (
        (transaction_type = 'WITHDRAWAL') = (withdrawal_id IS NOT NULL)
    );

ALTER TABLE doctor_financial_transactions
    DROP CONSTRAINT ck_doctor_financial_type;
ALTER TABLE doctor_financial_transactions
    ADD CONSTRAINT ck_doctor_financial_type CHECK (transaction_type IN (
        'APPOINTMENT_EARNING', 'CANCELLATION_COMPENSATION', 'CANCELLATION_PENALTY',
        'DEBT_CREATED', 'DEBT_REPAID', 'EARNING_REVERSAL', 'WITHDRAWAL'));

CREATE TRIGGER trg_doctor_withdrawals_append_only
    BEFORE UPDATE OR DELETE ON doctor_withdrawals
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_reject_financial_history_mutation();
CREATE TRIGGER trg_doctor_withdrawals_no_truncate
    BEFORE TRUNCATE ON doctor_withdrawals
    FOR EACH STATEMENT EXECUTE FUNCTION fn_hamyar_reject_financial_history_mutation();
CREATE TRIGGER trg_doctor_financial_transactions_no_truncate
    BEFORE TRUNCATE ON doctor_financial_transactions
    FOR EACH STATEMENT EXECUTE FUNCTION fn_hamyar_reject_financial_history_mutation();

CREATE FUNCTION fn_hamyar_validate_doctor_withdrawal_ledger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
          FROM doctor_financial_transactions t
         WHERE t.withdrawal_id = NEW.id
           AND t.account_id = NEW.account_id
           AND t.transaction_type = 'WITHDRAWAL'
           AND t.amount = NEW.amount
           AND t.available_balance_after = NEW.available_balance_after
           AND t.outstanding_debt_after = NEW.outstanding_debt_after
           AND t.reference_type = 'WITHDRAWAL'
           AND t.reference_id = NEW.id
    ) THEN
        RAISE EXCEPTION 'Completed doctor withdrawal must have its matching ledger entry'
            USING ERRCODE = '23514';
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER trg_doctor_withdrawal_requires_ledger
    AFTER INSERT ON doctor_withdrawals
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_validate_doctor_withdrawal_ledger();
