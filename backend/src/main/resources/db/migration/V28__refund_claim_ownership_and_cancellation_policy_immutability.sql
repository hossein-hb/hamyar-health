-- A claim token identifies the current refund worker claim; the idempotency key remains stable
-- across retries and is intentionally unchanged. Existing rows may have a null token until reclaimed.
ALTER TABLE refund_transactions
    ADD COLUMN claim_token UUID;

-- Cancellation policy terms are historical. The active flag may only be deactivated; a new
-- version is inserted to activate changed terms.
CREATE FUNCTION fn_hamyar_protect_cancellation_policy_history() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Cancellation policy history is immutable';
    END IF;

    IF NEW.version IS DISTINCT FROM OLD.version
       OR NEW.hamyar_penalty_share_rate IS DISTINCT FROM OLD.hamyar_penalty_share_rate
       OR NEW.doctor_penalty_share_rate IS DISTINCT FROM OLD.doctor_penalty_share_rate
       OR NEW.created_by IS DISTINCT FROM OLD.created_by
       OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
        RAISE EXCEPTION 'Cancellation policy terms are immutable; create a new version';
    END IF;

    IF OLD.active = FALSE AND NEW.active = TRUE THEN
        RAISE EXCEPTION 'An inactive cancellation policy cannot be reactivated; create a new version';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_cancellation_policies_immutable_terms
    BEFORE UPDATE OR DELETE ON cancellation_policies
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_protect_cancellation_policy_history();
