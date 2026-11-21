package ir.ArkByte.hamyar.audit.service;

import org.hibernate.dialect.Dialect;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

/**
 * Application side of the audit trail.
 *
 * <p>The {@code audit_logs} rows are written exclusively by the four database triggers of ERD D23;
 * the application must never insert them (the entity is {@code @Immutable} and
 * {@link ir.ArkByte.hamyar.audit.repository.AuditLogRepository} deliberately has no write method).
 * What the application <em>does</em> contribute is the actor: the triggers read the
 * transaction-local setting {@code hamyar.user_id}, so every sensitive write calls
 * {@link #recordActor(Long)} inside its own transaction and the resulting audit rows name the real
 * user instead of {@code NULL}.</p>
 *
 * <p>There is no audit endpoint in API v2 ({@code GET /audit-logs/me} was removed because no
 * read-audit infrastructure exists and the table is admin-only), so this service exposes no query
 * method and no DTO.</p>
 */
@Service
public class AuditService {

    /** Transaction-local setting read by {@code fn_audit_row} (ERD D23). */
    private static final String ACTOR_SETTING = "select set_config('hamyar.user_id', :actor, true)";

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final EntityManager entityManager;
    private final EntityManagerFactory entityManagerFactory;
    private volatile Boolean postgres;

    public AuditService(EntityManager entityManager, EntityManagerFactory entityManagerFactory) {
        this.entityManager = entityManager;
        this.entityManagerFactory = entityManagerFactory;
    }

    /**
     * Names the acting user for the audit triggers of the current transaction.
     *
     * <p>Joins the caller's transaction when there is one: the setting is transaction-local, so it
     * must be written in the same transaction as the audited change. A no-op on engines without the
     * setting (the embedded H2 used by tests) and when the caller is unknown.</p>
     *
     * @param userId the authenticated user, or {@code null} for a system operation
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public void recordActor(Long userId) {
        if (userId == null || !isPostgres()) {
            return;
        }
        entityManager.createNativeQuery(ACTOR_SETTING)
                .setParameter("actor", userId.toString())
                .getSingleResult();
    }

    /**
     * Database audit triggers and {@code set_config} are PostgreSQL-specific.
     *
     * <p>Detected from the Hibernate dialect instead of opening a JDBC connection, and cached for
     * the life of the JVM: the previous version borrowed a pooled connection on every call, which
     * put a database round trip on each sensitive write even after the result was known.</p>
     */
    private boolean isPostgres() {
        Boolean cached = postgres;
        if (cached != null) {
            return cached;
        }
        boolean detected = false;
        try {
            SessionFactoryImplementor sessionFactory =
                    entityManagerFactory.unwrap(SessionFactoryImplementor.class);
            Dialect dialect = sessionFactory.getJdbcServices().getJdbcEnvironment().getDialect();
            detected = dialect instanceof PostgreSQLDialect;
        } catch (RuntimeException exception) {
            log.debug("cannot detect the database dialect; audit actor will not be recorded", exception);
        }
        postgres = detected;
        return detected;
    }
}
