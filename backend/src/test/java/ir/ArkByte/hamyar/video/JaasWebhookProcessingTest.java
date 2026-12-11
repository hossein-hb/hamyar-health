package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;
import ir.ArkByte.hamyar.video.repository.JaasWebhookEventRepository;
import ir.ArkByte.hamyar.video.service.JaasWebhookClaimService;
import ir.ArkByte.hamyar.video.service.JaasWebhookEventProcessor;
import ir.ArkByte.hamyar.video.service.JaasWebhookHandler;

/**
 * The processing lifecycle of the inbox: claim one event, run one attempt, record the outcome, and
 * recover what a dead worker left behind.
 *
 * <p>Every cooperative bean opens its own transaction, so the class runs without a wrapping test
 * transaction: an uncommitted row is invisible to a claim, and that is the behaviour under test.</p>
 */
@DataJpaTest
@EnableConfigurationProperties(JaasProperties.class)
@Import({JaasWebhookClaimService.class, JaasWebhookEventProcessor.class,
        JaasWebhookProcessingTest.TestConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JaasWebhookProcessingTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
    private static final String BODY = "{\"eventType\":\"PARTICIPANT_JOINED\",\"sessionId\":\"s-1\"}";
    private static final String SUPPORTED = "PARTICIPANT_JOINED";

    @Autowired
    private JaasWebhookEventRepository repository;

    @Autowired
    private JaasWebhookClaimService claimService;

    @Autowired
    private JaasWebhookEventProcessor processor;

    @Autowired
    private RecordingHandler handler;

    @Autowired
    private JaasProperties properties;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        Clock webhookTestClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        /** Pretends to be the mapping handler of a later task; it only records and can fail on cue. */
        @Bean
        RecordingHandler recordingHandler() {
            return new RecordingHandler();
        }
    }

    @BeforeEach
    void cleanInbox() {
        repository.deleteAll();
        handler.reset();
    }

    @Test
    @DisplayName("a claimed event is processed once and ends as PROCESSED with its attempt counted")
    void claimedEventIsProcessed() {
        JaasWebhookEvent event = store("key-ok", SUPPORTED, 1000L);
        String token = claim(event.getId());

        processor.process(event.getId(), token);

        JaasWebhookEvent stored = reload(event.getId());
        assertEquals(JaasWebhookEventStatus.PROCESSED, stored.getStatus());
        assertEquals(1, stored.getAttempts());
        assertEquals(NOW, stored.getProcessedAt());
        assertNull(stored.getClaimToken());
        assertNull(stored.getClaimedAt());
        assertNull(stored.getNextAttemptAt());
        assertNull(stored.getErrorCode());
        assertEquals(List.of("key-ok"), handler.handledKeys());
    }

    @Test
    @DisplayName("two workers that claim the same event: exactly one wins the row")
    void concurrentClaimsTakeOneRow() throws Exception {
        JaasWebhookEvent event = store("key-race", SUPPORTED, 1000L);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Optional<String>> attempt = () -> {
                start.await(5, TimeUnit.SECONDS);
                return claimService.claim(event.getId());
            };
            List<Future<Optional<String>>> results =
                    List.of(executor.submit(attempt), executor.submit(attempt));
            start.countDown();

            int winners = 0;
            for (Future<Optional<String>> result : results) {
                if (result.get(10, TimeUnit.SECONDS).isPresent()) {
                    winners++;
                }
            }

            assertEquals(1, winners, "exactly one worker must own the event");
            JaasWebhookEvent stored = reload(event.getId());
            assertEquals(JaasWebhookEventStatus.PROCESSING, stored.getStatus());
            assertEquals(1, stored.getAttempts(), "only the winning claim counts an attempt");
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("a failed attempt changes nothing before it is recorded, then returns the event to the queue")
    void failedAttemptIsRescheduled() {
        JaasWebhookEvent event = store("key-retry", SUPPORTED, 1000L);
        String token = claim(event.getId());
        handler.failNextAttempt();

        assertThrows(IllegalStateException.class, () -> processor.process(event.getId(), token));

        JaasWebhookEvent afterFailure = reload(event.getId());
        assertEquals(JaasWebhookEventStatus.PROCESSING, afterFailure.getStatus(),
                "a failed attempt must not be marked processed");
        assertNull(afterFailure.getProcessedAt());

        claimService.recordFailure(event.getId(), token);

        JaasWebhookEvent stored = reload(event.getId());
        assertEquals(JaasWebhookEventStatus.PENDING, stored.getStatus());
        assertEquals(1, stored.getAttempts());
        assertEquals(NOW.plusSeconds(properties.getWebhookProcessingRetryBaseSeconds()),
                stored.getNextAttemptAt());
        assertEquals(JaasWebhookClaimService.FAILURE_CODE, stored.getErrorCode());
        assertNull(stored.getClaimToken());
        assertNull(stored.getProcessedAt());
        assertTrue(claimService.claim(event.getId()).isEmpty(), "a backed-off event is not due yet");
    }

    @Test
    @DisplayName("attempts are bounded: the last failure ends the event as terminal FAILED")
    void attemptsAreBounded() {
        JaasWebhookEvent event = store("key-terminal", SUPPORTED, 1000L);
        String token = "claim-of-the-last-attempt";
        int maxAttempts = properties.getWebhookProcessingMaxAttempts();
        event.setStatus(JaasWebhookEventStatus.PROCESSING);
        event.setClaimToken(token);
        event.setClaimedAt(NOW);
        event.setAttempts(maxAttempts);
        repository.saveAndFlush(event);

        claimService.recordFailure(event.getId(), token);

        JaasWebhookEvent stored = reload(event.getId());
        assertEquals(JaasWebhookEventStatus.FAILED, stored.getStatus());
        assertEquals(maxAttempts, stored.getAttempts());
        assertEquals(NOW, stored.getProcessedAt());
        assertEquals(JaasWebhookClaimService.FAILURE_CODE, stored.getErrorCode());
        assertNull(stored.getClaimToken());
        assertTrue(claimService.claim(event.getId()).isEmpty(), "a terminal failure is never retried");
        assertEquals(List.of(), repository.findDueIds(JaasWebhookEventStatus.PENDING, NOW,
                PageRequest.of(0, 10)));
    }

    @Test
    @DisplayName("a claim left behind by a crashed worker is recovered and can be claimed again")
    void abandonedClaimIsRecovered() {
        JaasWebhookEvent event = store("key-crash", SUPPORTED, 1000L);
        String lostToken = claim(event.getId());
        event = reload(event.getId());
        event.setClaimedAt(NOW.minusSeconds(properties.getWebhookProcessingClaimLeaseSeconds() + 60));
        repository.saveAndFlush(event);

        assertEquals(1, claimService.recoverAbandoned());

        JaasWebhookEvent recovered = reload(event.getId());
        assertEquals(JaasWebhookEventStatus.PENDING, recovered.getStatus());
        assertNull(recovered.getClaimToken());
        assertEquals(NOW, recovered.getNextAttemptAt());

        Optional<String> secondClaim = claimService.claim(event.getId());
        assertTrue(secondClaim.isPresent());
        assertFalse(lostToken.equals(secondClaim.get()), "the recovery must issue a new claim token");
    }

    @Test
    @DisplayName("a crashed worker whose attempts are spent leaves a terminal FAILED row")
    void abandonedClaimWithoutAttemptsFails() {
        JaasWebhookEvent event = store("key-poison", SUPPORTED, 1000L);
        event.setStatus(JaasWebhookEventStatus.PROCESSING);
        event.setClaimToken("claim-of-a-dead-worker");
        event.setClaimedAt(NOW.minusSeconds(properties.getWebhookProcessingClaimLeaseSeconds() + 60));
        event.setAttempts(properties.getWebhookProcessingMaxAttempts());
        repository.saveAndFlush(event);

        assertEquals(1, claimService.recoverAbandoned());

        JaasWebhookEvent stored = reload(event.getId());
        assertEquals(JaasWebhookEventStatus.FAILED, stored.getStatus());
        assertEquals(NOW, stored.getProcessedAt());
        assertEquals(JaasWebhookClaimService.FAILURE_CODE, stored.getErrorCode());
        assertTrue(claimService.claim(event.getId()).isEmpty());
    }

    @Test
    @DisplayName("an unknown event type is ignored once, without a handler and without a retry")
    void unknownEventTypeIsIgnored() {
        JaasWebhookEvent event = store("key-unknown", "SOMETHING_NEW", 1000L);
        String token = claim(event.getId());

        processor.process(event.getId(), token);

        JaasWebhookEvent stored = reload(event.getId());
        assertEquals(JaasWebhookEventStatus.IGNORED, stored.getStatus());
        assertEquals(JaasWebhookEventProcessor.UNSUPPORTED_EVENT_CODE, stored.getErrorCode());
        assertEquals(NOW, stored.getProcessedAt());
        assertEquals(List.of(), handler.handledKeys());
        assertTrue(claimService.claim(event.getId()).isEmpty());
    }

    @Test
    @DisplayName("the work list follows the JaaS event timestamp, not insertion order or the retry delay")
    void dueEventsFollowTheEventTimestamp() {
        JaasWebhookEvent late = store("key-ts-late", SUPPORTED, 3000L);
        JaasWebhookEvent early = store("key-ts-early", SUPPORTED, 1000L);
        JaasWebhookEvent middle = store("key-ts-middle", SUPPORTED, 2000L);
        JaasWebhookEvent waiting = store("key-ts-waiting", SUPPORTED, 1500L);
        waiting = reload(waiting.getId());
        waiting.setNextAttemptAt(NOW.plusSeconds(120));
        repository.saveAndFlush(waiting);

        List<Long> due = repository.findDueIds(JaasWebhookEventStatus.PENDING, NOW,
                PageRequest.of(0, 10));

        assertEquals(List.of(early.getId(), middle.getId(), late.getId()), due);
    }

    @Test
    @DisplayName("a worker whose claim was recovered cannot finish an event that another worker owns")
    void staleWorkerCannotFinishTheEvent() {
        JaasWebhookEvent event = store("key-fence", SUPPORTED, 1000L);
        String staleToken = claim(event.getId());
        event = reload(event.getId());
        event.setClaimedAt(NOW.minusSeconds(properties.getWebhookProcessingClaimLeaseSeconds() + 60));
        repository.saveAndFlush(event);
        claimService.recoverAbandoned();
        String currentToken = claim(event.getId());

        processor.process(event.getId(), staleToken);

        JaasWebhookEvent stored = reload(event.getId());
        assertEquals(JaasWebhookEventStatus.PROCESSING, stored.getStatus());
        assertEquals(currentToken, stored.getClaimToken());
        assertEquals(List.of(), handler.handledKeys());

        processor.process(event.getId(), currentToken);

        assertEquals(JaasWebhookEventStatus.PROCESSED, reload(event.getId()).getStatus());
        assertEquals(List.of("key-fence"), handler.handledKeys());
    }

    private JaasWebhookEvent store(String key, String eventType, long eventTs) {
        return repository.saveAndFlush(new JaasWebhookEvent(key, eventType, eventTs, BODY));
    }

    private String claim(Long id) {
        return claimService.claim(id).orElseThrow();
    }

    private JaasWebhookEvent reload(Long id) {
        return repository.findById(id).orElseThrow();
    }

    /** Stands in for the handler a later task will add; records what it was asked to process. */
    static class RecordingHandler implements JaasWebhookHandler {

        private final List<String> handled = new ArrayList<>();
        private boolean failNext;

        @Override
        public boolean supports(String eventType) {
            return SUPPORTED.equals(eventType);
        }

        @Override
        public JaasWebhookEventStatus handle(JaasWebhookEvent event) {
            if (failNext) {
                throw new IllegalStateException("processing failed on purpose");
            }
            handled.add(event.getIdempotencyKey());
            return JaasWebhookEventStatus.PROCESSED;
        }

        void failNextAttempt() {
            failNext = true;
        }

        List<String> handledKeys() {
            return List.copyOf(handled);
        }

        void reset() {
            handled.clear();
            failNext = false;
        }
    }
}
