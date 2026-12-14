-- Commission policy versions are historical financial terms. New terms require a new row;
-- the only permitted update is deactivating the currently active version.
ALTER TABLE commission_policies
    ADD CONSTRAINT ck_commission_policy_version_positive CHECK (version > 0);

CREATE FUNCTION fn_hamyar_protect_commission_policy_history() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'TRUNCATE' THEN
        RAISE EXCEPTION 'Commission policy history cannot be truncated';
    END IF;

    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Commission policy history cannot be deleted; create a new version';
    END IF;

    IF NEW.id IS DISTINCT FROM OLD.id
       OR NEW.version IS DISTINCT FROM OLD.version
       OR NEW.rate IS DISTINCT FROM OLD.rate
       OR NEW.created_by IS DISTINCT FROM OLD.created_by
       OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
        RAISE EXCEPTION 'Commission policy terms are immutable; create a new version';
    END IF;

    IF OLD.active IS DISTINCT FROM TRUE OR NEW.active IS DISTINCT FROM FALSE THEN
        RAISE EXCEPTION 'Commission policies may only transition from active to inactive';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_commission_policies_immutable_history
    BEFORE UPDATE OR DELETE ON commission_policies
    FOR EACH ROW EXECUTE FUNCTION fn_hamyar_protect_commission_policy_history();

-- Row-level DELETE triggers do not fire for TRUNCATE.
CREATE TRIGGER trg_commission_policies_no_truncate
    BEFORE TRUNCATE ON commission_policies
    FOR EACH STATEMENT EXECUTE FUNCTION fn_hamyar_protect_commission_policy_history();
