package ir.ArkByte.hamyar.audit.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.audit.domain.AuditLog;

/**
 * Persistence access for the immutable {@link AuditLog} table.
 *
 * <p>Rows are written exclusively by the four database audit triggers; the application never
 * inserts or updates them. API v2 exposes no audit endpoint ({@code GET /audit-logs/me} was removed
 * because no read-audit infrastructure exists), so the inherited read surface is the whole
 * contract.</p>
 */
@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
}
