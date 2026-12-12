package ir.ArkByte.hamyar.video.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;
import ir.ArkByte.hamyar.video.repository.JaasWebhookEventRepository;

/**
 * Runs one processing attempt of one claimed inbox event.
 *
 * <p>The attempt is its own transaction and it locks the row {@code FOR UPDATE} first, so the claim
 * cannot be recovered by another worker while the handler runs, and the handler's database work and
 * the status update commit together: either both are durable or neither is. A handler exception
 * propagates and rolls the whole attempt back, which leaves the row in {@code PROCESSING} for the
 * caller to reschedule; nothing is marked processed before its work is committed.</p>
 *
 * <p>The stored claim token is the fence. A worker whose claim was recovered finds a different token
 * and does nothing, so a slow worker cannot overwrite the outcome of the worker that owns the row.</p>
 */
@Service
public class JaasWebhookEventProcessor {

    /** {@code error_code} of an event that this installation has no handler for. */
    public static final String UNSUPPORTED_EVENT_CODE = "UNSUPPORTED";

    private static final Logger log = LoggerFactory.getLogger(JaasWebhookEventProcessor.class);

    private final JaasWebhookEventRepository repository;
    private final List<JaasWebhookHandler> handlers;
    private final Clock clock;

    public JaasWebhookEventProcessor(JaasWebhookEventRepository repository,
                                     List<JaasWebhookHandler> handlers,
                                     Clock clock) {
        this.repository = repository;
        this.handlers = handlers;
        this.clock = clock;
    }

    /**
     * Processes one event that the caller has already claimed.
     *
     * <p>Returns without changing anything when the claim is gone: the event was recovered and is
     * owned elsewhere, or it already finished. Unknown and currently unsupported event types are
     * stored events too, so they end as {@code IGNORED} and are never retried.</p>
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void process(Long id, String claimToken) {
        JaasWebhookEvent event = repository.findByIdForUpdate(id).orElse(null);
        if (event == null || event.getStatus() != JaasWebhookEventStatus.PROCESSING
                || claimToken == null || !claimToken.equals(event.getClaimToken())) {
            log.info("jaas webhook claim lost before processing: id={}", id);
            return;
        }

        JaasWebhookHandler handler = resolve(event.getEventType());
        if (handler == null) {
            finish(event, JaasWebhookEventStatus.IGNORED, UNSUPPORTED_EVENT_CODE);
            log.info("jaas webhook event ignored, no handler: type={}", event.getEventType());
            return;
        }

        JaasWebhookEventStatus outcome = handler.handle(event);
        if (outcome != JaasWebhookEventStatus.PROCESSED && outcome != JaasWebhookEventStatus.IGNORED) {
            throw new IllegalStateException("a JaaS webhook handler must answer PROCESSED or IGNORED");
        }
        finish(event, outcome, null);
    }

    private JaasWebhookHandler resolve(String eventType) {
        for (JaasWebhookHandler handler : handlers) {
            if (handler.supports(eventType)) {
                return handler;
            }
        }
        return null;
    }

    /** Marks the end of the lifecycle; {@code attempts} keeps what claim time already counted. */
    private void finish(JaasWebhookEvent event, JaasWebhookEventStatus outcome, String errorCode) {
        Instant now = clock.instant();
        event.setStatus(outcome);
        event.setProcessedAt(now);
        event.setClaimToken(null);
        event.setClaimedAt(null);
        event.setNextAttemptAt(null);
        event.setErrorCode(errorCode);
    }
}
