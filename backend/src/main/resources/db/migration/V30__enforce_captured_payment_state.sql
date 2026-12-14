-- Captured value is established only when a verified full capture is recorded and is immutable.
ALTER TABLE payments
    ADD CONSTRAINT ck_payments_capture_matches_status CHECK (
        (status IN ('APPROVED', 'PARTIALLY_REFUNDED', 'REFUNDED') AND captured_amount > 0.00)
        OR (status IN ('PENDING', 'REJECTED', 'CANCELED', 'EXPIRED')
            AND captured_amount = 0.00 AND amount_refunded = 0.00 AND refund_reserved_amount = 0.00)
    );

CREATE FUNCTION fn_hamyar_keep_captured_amount_immutable() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.captured_amount > 0.00 AND NEW.captured_amount IS DISTINCT FROM OLD.captured_amount THEN
        RAISE EXCEPTION 'Captured payment amount is immutable';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_payments_captured_amount_immutable
    BEFORE UPDATE OF captured_amount ON payments
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_keep_captured_amount_immutable();
