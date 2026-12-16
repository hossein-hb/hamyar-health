-- Record every change of a doctor's consultation fees in audit_logs with the actor set by
-- AuditService.recordActor(...) in the same transaction. The full old/new doctor rows are stored
-- by the existing fn_audit_row() function, so both the previous and the new fee values are kept.
ALTER TABLE audit_logs DROP CONSTRAINT ck_audit_table;
ALTER TABLE audit_logs ADD CONSTRAINT ck_audit_table
    CHECK (table_name IN ('appointments', 'prescriptions', 'prescription_items',
                          'medical_documents', 'doctors'));

CREATE TRIGGER tr_audit_doctor_pricing
    AFTER UPDATE OF fee_in_person, fee_virtual ON doctors
    FOR EACH ROW
    WHEN (OLD.fee_in_person IS DISTINCT FROM NEW.fee_in_person
          OR OLD.fee_virtual IS DISTINCT FROM NEW.fee_virtual)
    EXECUTE FUNCTION fn_audit_row();
