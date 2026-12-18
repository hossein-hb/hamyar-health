-- Prescription documents uploaded by the assigned doctor of a COMPLETED appointment.
-- These are uploaded files, not the structured prescriptions/prescription_items tables.
CREATE TABLE prescription_documents (
    id                  BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    appointment_id      BIGINT       NOT NULL,
    uploaded_by_user_id BIGINT       NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    file_name           VARCHAR(255) NOT NULL,
    storage_key         VARCHAR(500) NOT NULL,
    mime_type           VARCHAR(100) NOT NULL,
    file_size           INTEGER      NOT NULL,
    uploaded_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_presc_docs_appointment FOREIGN KEY (appointment_id)
        REFERENCES appointments (id) ON DELETE RESTRICT,
    CONSTRAINT uq_presc_docs_storage_key UNIQUE (storage_key),
    CONSTRAINT ck_presc_docs_file_name CHECK (
        length(btrim(file_name)) > 0 AND file_name !~ '[/\\]'),
    CONSTRAINT ck_presc_docs_storage_key CHECK (
        storage_key ~ '^[A-Za-z0-9][A-Za-z0-9/_.-]*$' AND storage_key !~ '\\.\\.'),
    CONSTRAINT ck_presc_docs_mime CHECK (
        mime_type IN ('application/pdf', 'image/jpeg', 'image/png')),
    CONSTRAINT ck_presc_docs_size CHECK (file_size > 0 AND file_size <= 10485760)
);
CREATE INDEX ix_presc_docs_appointment ON prescription_documents (appointment_id, uploaded_at);
CREATE INDEX ix_presc_docs_uploader ON prescription_documents (uploaded_by_user_id);

-- Only the assigned doctor may upload, and only while the appointment is COMPLETED.
CREATE FUNCTION fn_check_prescription_document_uploader() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    PERFORM 1
      FROM appointments a
      JOIN doctors d ON d.id = a.doctor_id
     WHERE a.id = NEW.appointment_id
       AND a.status = 'COMPLETED'
       AND d.user_id = NEW.uploaded_by_user_id
       FOR SHARE OF a;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'user % cannot attach a prescription document to appointment %',
            NEW.uploaded_by_user_id, NEW.appointment_id
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER tr_presc_docs_check_uploader
    BEFORE INSERT OR UPDATE OF appointment_id, uploaded_by_user_id ON prescription_documents
    FOR EACH ROW EXECUTE FUNCTION fn_check_prescription_document_uploader();

CREATE TABLE prescription_document_access_logs (
    id                     BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    prescription_document_id BIGINT    NOT NULL REFERENCES prescription_documents (id) ON DELETE RESTRICT,
    accessed_by            BIGINT      NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    action                 VARCHAR(10) NOT NULL,
    accessed_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_presc_doc_access_action CHECK (action IN ('VIEW', 'DOWNLOAD'))
);
CREATE INDEX ix_presc_doc_access_document
    ON prescription_document_access_logs (prescription_document_id, accessed_at);
CREATE INDEX ix_presc_doc_access_user
    ON prescription_document_access_logs (accessed_by, accessed_at);

ALTER TABLE audit_logs DROP CONSTRAINT ck_audit_table;
ALTER TABLE audit_logs ADD CONSTRAINT ck_audit_table
    CHECK (table_name IN ('appointments', 'prescriptions', 'prescription_items',
                          'medical_documents', 'doctors', 'prescription_documents'));

CREATE TRIGGER tr_audit_prescription_documents
    AFTER INSERT OR UPDATE OR DELETE ON prescription_documents
    FOR EACH ROW EXECUTE FUNCTION fn_audit_row();
