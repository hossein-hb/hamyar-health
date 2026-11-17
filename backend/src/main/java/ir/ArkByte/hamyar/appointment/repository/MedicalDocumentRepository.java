package ir.ArkByte.hamyar.appointment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.MedicalDocument;

/**
 * Persistence access for {@link MedicalDocument} metadata rows.
 *
 * <p>API v2 defines no document upload/download endpoint, so only the inherited CRUD surface is
 * needed. Read access to {@code document_access_logs} rows is recorded by the service that will
 * expose documents later.</p>
 */
@Repository
public interface MedicalDocumentRepository extends JpaRepository<MedicalDocument, Long> {
}
