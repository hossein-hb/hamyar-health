package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;
import ir.ArkByte.hamyar.video.repository.JaasWebhookEventRepository;
import ir.ArkByte.hamyar.video.service.JaasWebhookEventWriter;
import ir.ArkByte.hamyar.video.service.JaasWebhookIntakeService;

/**
 * The inbox dedupe: {@code uq_jaas_events_idempotency} is the mechanism, and a repeated delivery of
 * the same {@code idempotencyKey} must leave exactly one row and never fail the caller.
 */
@DataJpaTest
@Import({JaasWebhookIntakeService.class, JaasWebhookEventWriter.class})
class JaasWebhookIntakeServiceTest {

    private static final String BODY = "{\"eventType\":\"PARTICIPANT_JOINED\",\"sessionId\":\"s-1\"}";

    @Autowired
    private JaasWebhookIntakeService intakeService;

    @Autowired
    private JaasWebhookEventRepository repository;

    @Test
    @DisplayName("a new delivery is stored as PENDING and reported as new")
    void newDeliveryIsStored() {
        assertTrue(intakeService.store(event("key-new")));
        assertEquals(1, repository.countByIdempotencyKey("key-new"));

        JaasWebhookEvent stored = repository.findByIdempotencyKey("key-new").orElseThrow();
        assertEquals(JaasWebhookEventStatus.PENDING, stored.getStatus());
        assertEquals(0, stored.getAttempts());
        assertEquals("PARTICIPANT_JOINED", stored.getEventType());
    }

    @Test
    @DisplayName("a repeated delivery is reported as duplicate and adds no row")
    void duplicateDeliveryAddsNoRow() {
        assertTrue(intakeService.store(event("key-duplicate")));
        assertEquals(false, intakeService.store(event("key-duplicate")));
        assertEquals(1, repository.countByIdempotencyKey("key-duplicate"));
    }

    /**
     * Two deliveries of the same event at the same moment: each runs in its own transaction (the
     * test transaction is suspended), so this exercises the real unique constraint rather than a
     * read-then-write check that a race could slip through.
     */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("two concurrent deliveries of the same key create exactly one row")
    void concurrentDuplicatesCreateOneRow() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> attempt = () -> {
                start.await(5, TimeUnit.SECONDS);
                return intakeService.store(event("key-concurrent"));
            };
            List<Future<Boolean>> results = List.of(executor.submit(attempt), executor.submit(attempt));
            start.countDown();

            int created = 0;
            for (Future<Boolean> result : results) {
                if (result.get(10, TimeUnit.SECONDS)) {
                    created++;
                }
            }

            assertEquals(1, created, "exactly one of the two deliveries must insert the row");
            assertEquals(1, repository.countByIdempotencyKey("key-concurrent"));
        } finally {
            executor.shutdownNow();
        }
    }

    private static JaasWebhookEvent event(String key) {
        return new JaasWebhookEvent(key, "PARTICIPANT_JOINED", 1765360800000L, BODY);
    }
}
