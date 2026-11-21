package ir.ArkByte.hamyar.appointment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.DocumentAccessLog;

/**
 * Persistence access for the append-only {@link DocumentAccessLog} table.
 *
 * <p>The rows are written by the document flow, but API v2 exposes neither a document nor an
 * access-log endpoint, so no query method is required yet.</p>
 */
@Repository
public interface DocumentAccessLogRepository extends JpaRepository<DocumentAccessLog, Long> {
}
