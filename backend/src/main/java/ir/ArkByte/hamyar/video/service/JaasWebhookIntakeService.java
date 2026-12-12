package ir.ArkByte.hamyar.video.service;

import java.sql.SQLException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.repository.JaasWebhookEventRepository;

/**
 * Stores a verified delivery in the inbox and reports whether it was new.
 *
 * <p>Deduplication is left to the database. Two deliveries of the same event carry the same
 * {@code idempotencyKey}, and {@code uq_jaas_events_idempotency} lets exactly one of them insert;
 * the loser fails with SQLState {@code 23505} and is reported as a duplicate. That is atomic under
 * concurrency without a read-then-write race, and it needs no lock or in-memory map.</p>
 *
 * <p>The insert runs in its own transaction ({@link JaasWebhookEventWriter}), so a duplicate rolls
 * back only that statement and never consumes the caller's transaction.</p>
 */
@Service
public class JaasWebhookIntakeService {

    private static final Logger log = LoggerFactory.getLogger(JaasWebhookIntakeService.class);

    /** PostgreSQL and H2 both report a unique-constraint violation with this SQLState. */
    private static final String UNIQUE_VIOLATION = "23505";

    private final JaasWebhookEventRepository repository;
    private final JaasWebhookEventWriter writer;

    public JaasWebhookIntakeService(JaasWebhookEventRepository repository,
                                    JaasWebhookEventWriter writer) {
        this.repository = repository;
        this.writer = writer;
    }

    /**
     * Inserts the event unless its {@code idempotencyKey} is already stored.
     *
     * @return {@code true} when the row is new, {@code false} when this was a duplicate delivery
     */
    public boolean store(JaasWebhookEvent event) {
        // Cheap path for a plain repeat: no exception, no aborted statement.
        if (repository.existsByIdempotencyKey(event.getIdempotencyKey())) {
            log.info("jaas webhook duplicate ignored: type={}", event.getEventType());
            return false;
        }
        try {
            writer.insert(event);
            log.info("jaas webhook accepted: type={}", event.getEventType());
            return true;
        } catch (DataIntegrityViolationException exception) {
            if (!isUniqueViolation(exception)) {
                throw exception;
            }
            // The other concurrent delivery won the unique key; its own transaction owns the row.
            log.info("jaas webhook duplicate ignored: type={}", event.getEventType());
            return false;
        }
    }

    private static boolean isUniqueViolation(DataIntegrityViolationException exception) {
        Throwable cause = exception.getMostSpecificCause();
        return cause instanceof SQLException sql && UNIQUE_VIOLATION.equals(sql.getSQLState());
    }
}
