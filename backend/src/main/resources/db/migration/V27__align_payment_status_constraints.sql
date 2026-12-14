-- Keep the payment table constraints aligned with PaymentStatus and refund lifecycle states.
-- V1-V20 remain immutable; existing payment rows satisfy the original checks and are preserved.
ALTER TABLE payments
    DROP CONSTRAINT ck_payments_status,
    ADD CONSTRAINT ck_payments_status CHECK (status IN (
        'PENDING', 'APPROVED', 'REJECTED', 'CANCELED', 'EXPIRED',
        'PARTIALLY_REFUNDED', 'REFUNDED')),
    DROP CONSTRAINT ck_payments_approved_paid_at,
    ADD CONSTRAINT ck_payments_approved_paid_at CHECK (
        (status IN ('APPROVED', 'PARTIALLY_REFUNDED', 'REFUNDED') AND paid_at IS NOT NULL)
        OR (status IN ('PENDING', 'REJECTED', 'CANCELED', 'EXPIRED') AND paid_at IS NULL)
    );
