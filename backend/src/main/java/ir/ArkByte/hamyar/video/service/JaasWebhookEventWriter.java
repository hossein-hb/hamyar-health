package ir.ArkByte.hamyar.video.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.repository.JaasWebhookEventRepository;

/**
 * Inserts one inbox row in its own transaction.
 *
 * <p>It is a separate bean on purpose. A unique-constraint violation aborts the statement and the
 * transaction that carried it, so a caller cannot catch the failure and then commit the same
 * transaction. Handing the insert to a nested transaction means the duplicate attempt rolls back
 * alone and the caller sees a clean, translated {@code DataIntegrityViolationException}.</p>
 */
@Component
public class JaasWebhookEventWriter {

    private final JaasWebhookEventRepository repository;

    public JaasWebhookEventWriter(JaasWebhookEventRepository repository) {
        this.repository = repository;
    }

    /** Stores the event; throws when the database rejects it (unique key, constraint). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insert(JaasWebhookEvent event) {
        repository.saveAndFlush(event);
    }
}
