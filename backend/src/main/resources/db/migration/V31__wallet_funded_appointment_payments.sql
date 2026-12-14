-- Persist the funding source so wallet-funded appointments cannot be sent to a gateway refund worker.
ALTER TABLE payments
    ADD COLUMN funding_source VARCHAR(12) NOT NULL DEFAULT 'GATEWAY',
    ADD CONSTRAINT ck_payments_funding_source
        CHECK (funding_source IN ('GATEWAY', 'WALLET')),
    ADD CONSTRAINT ck_payments_wallet_funding_fields
        CHECK (funding_source <> 'WALLET' OR (
            purpose = 'APPOINTMENT'
            AND gateway = 'INTERNAL_WALLET'
            AND authority IS NULL
            AND callback_url IS NULL
        ));

CREATE FUNCTION fn_hamyar_keep_payment_funding_source_immutable() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.funding_source IS DISTINCT FROM OLD.funding_source THEN
        RAISE EXCEPTION 'Payment funding source is immutable';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_payments_funding_source_immutable
    BEFORE UPDATE OF funding_source ON payments
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_keep_payment_funding_source_immutable();

ALTER TABLE refund_transactions
    DROP CONSTRAINT ck_refund_execution_mode,
    ADD CONSTRAINT ck_refund_execution_mode
        CHECK (execution_mode IN ('SIMULATED', 'WALLET'));

-- Wallet ledger corrections must be represented by compensating entries, not edits/deletes.
CREATE TRIGGER trg_wallet_transactions_append_only
    BEFORE UPDATE OR DELETE ON wallet_transactions
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_reject_financial_history_mutation();
