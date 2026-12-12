package ir.ArkByte.hamyar.video.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;
import ir.ArkByte.hamyar.video.repository.JaasWebhookEventRepository;

/**
 * Bookkeeping around one processing attempt: claim, release of abandoned claims, failure record.
 *
 * <p>Every method runs in its own short transaction and commits before the handler starts, because a
 * claim that is not committed is not a lock: two workers would see the same PENDING row. The claim
 * itself is one conditional {@code UPDATE} guarded by {@code status = 'PENDING'} and a due
 * {@code next_attempt_at}, so exactly one worker can win a row without {@code SELECT ... FOR UPDATE}
 * and without a read-then-write race.</p>
 *
 * <p>Attempts are counted at claim time, so a process that dies mid-flight still spends one. A claim
 * older than the lease is stale: the row returns to the queue when it has attempts left, and ends as
 * {@code FAILED} when it does not. The inbox row is never deleted and its body is never touched.</p>
 */
@Service
public class JaasWebhookClaimService {

    /** {@code error_code} of an event whose attempts are spent, or of one that failed an attempt. */
    public static final String FAILURE_CODE = "PROCESSING_FAILED";

    /** Upper bound of the exponential back-off, so a retry delay can never grow without limit. */
    private static final long MAX_BACKOFF_SECONDS = 3600;

    /** Largest exponent used for the back-off; 2^10 base delays already exceed the cap. */
    private static final int MAX_BACKOFF_EXPONENT = 10;

    private static final Logger log = LoggerFactory.getLogger(JaasWebhookClaimService.class);

    private final JaasWebhookEventRepository repository;
    private final JaasProperties properties;
    private final Clock clock;

    public JaasWebhookClaimService(JaasWebhookEventRepository repository, JaasProperties properties,
                                   Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Tries to take one PENDING, due event.
     *
     * @return the claim token that must be shown to change the row, or empty when another worker
     *         won the row or it is not due yet
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<String> claim(Long id) {
        String token = UUID.randomUUID().toString();
        int claimed = repository.claim(id, token, clock.instant(), JaasWebhookEventStatus.PENDING,
                JaasWebhookEventStatus.PROCESSING);
        return claimed == 1 ? Optional.of(token) : Optional.empty();
    }

    /**
     * Returns stale claims to the queue and fails the ones without attempts left.
     *
     * @return the number of rows moved
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int recoverAbandoned() {
        Instant now = clock.instant();
        Instant staleBefore = now.minusSeconds(leaseSeconds());
        int failed = repository.failAbandoned(staleBefore, now, maxAttempts(),
                JaasWebhookEventStatus.PROCESSING, JaasWebhookEventStatus.FAILED, FAILURE_CODE);
        // Runs after the failing update, so the rows it just closed are not released again.
        int released = repository.releaseAbandoned(staleBefore, now, JaasWebhookEventStatus.PROCESSING,
                JaasWebhookEventStatus.PENDING);
        if (failed + released > 0) {
            log.info("jaas webhook claims recovered: released={}, failed={}", released, failed);
        }
        return released + failed;
    }

    /**
     * Records a failed attempt of the worker that owns the claim.
     *
     * <p>Below the limit the event returns to {@code PENDING} with a back-off; at the limit it ends as
     * {@code FAILED}, a terminal state. Both updates carry the claim token, so a worker whose claim
     * was already recovered changes nothing.</p>
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long id, String claimToken) {
        Instant now = clock.instant();
        int attempts = repository.findById(id).map(JaasWebhookEvent::getAttempts).orElse(0);
        if (attempts >= maxAttempts()) {
            repository.markFailed(id, claimToken, FAILURE_CODE, now,
                    JaasWebhookEventStatus.PROCESSING, JaasWebhookEventStatus.FAILED);
            log.info("jaas webhook event {} failed for good after {} attempts", id, attempts);
            return;
        }
        repository.reschedule(id, claimToken, FAILURE_CODE, nextAttemptAt(attempts, now),
                JaasWebhookEventStatus.PROCESSING, JaasWebhookEventStatus.PENDING);
        log.info("jaas webhook event {} scheduled for another attempt ({})", id, attempts);
    }

    /** Exponential back-off from the configured base, capped, so retries never spin. */
    private Instant nextAttemptAt(int attempts, Instant now) {
        long base = Math.max(0, properties.getWebhookProcessingRetryBaseSeconds());
        int exponent = Math.min(Math.max(attempts - 1, 0), MAX_BACKOFF_EXPONENT);
        long delay = Math.min(base * (1L << exponent), MAX_BACKOFF_SECONDS);
        return now.plusSeconds(delay);
    }

    private int maxAttempts() {
        return Math.max(1, properties.getWebhookProcessingMaxAttempts());
    }

    private long leaseSeconds() {
        return Math.max(1, properties.getWebhookProcessingClaimLeaseSeconds());
    }
}
