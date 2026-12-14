-- Make refund capacity depend on confirmed captures and trace allocation-funded debt recovery.
ALTER TABLE payments
    ADD COLUMN captured_amount NUMERIC(19,2) NOT NULL DEFAULT 0.00;

-- Existing approved/refunded states represent a fully captured payment in this full-capture model.
UPDATE payments
   SET captured_amount = amount
 WHERE status IN ('APPROVED', 'PARTIALLY_REFUNDED', 'REFUNDED');

ALTER TABLE payments
    ADD CONSTRAINT ck_payments_captured_amount
        CHECK (captured_amount >= 0.00 AND captured_amount <= amount),
    ADD CONSTRAINT ck_payments_refunds_within_capture
        CHECK (amount_refunded >= 0.00 AND refund_reserved_amount >= 0.00
               AND amount_refunded + refund_reserved_amount <= captured_amount);

ALTER TABLE doctor_financial_transactions
    ADD COLUMN source_allocation_id BIGINT
        REFERENCES payment_allocations (id) ON DELETE RESTRICT;

-- Historical append-only ledger rows remain untouched. Their payment reference remains a
-- sufficient legacy fallback because each appointment payment has one doctor-earning allocation.
CREATE INDEX ix_doctor_financial_debt_recovery_source
    ON doctor_financial_transactions (source_allocation_id, transaction_type)
    WHERE source_allocation_id IS NOT NULL;
