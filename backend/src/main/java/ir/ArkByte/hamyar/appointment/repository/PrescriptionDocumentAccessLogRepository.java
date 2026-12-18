package ir.ArkByte.hamyar.appointment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.PrescriptionDocumentAccessLog;

/** Persistence access for the append-only {@link PrescriptionDocumentAccessLog} table. */
@Repository
public interface PrescriptionDocumentAccessLogRepository
        extends JpaRepository<PrescriptionDocumentAccessLog, Long> {
}
