package ir.ArkByte.hamyar.video.service;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;
import ir.ArkByte.hamyar.video.repository.JaasWebhookEventRepository;

/**
 * Polls the JaaS webhook inbox and processes what is due.
 *
 * <p>One poll: recover what a dead worker left behind, read the due ids ordered by the JaaS event
 * timestamp, then claim and process each one in its own transaction. Every event is isolated, so one
 * failing event cannot roll back or stop the rest. A step that throws is recorded with
 * {@link JaasWebhookClaimService#recordFailure} and the loop continues.</p>
 *
 * <p>The loop deliberately has no ordering guarantee beyond "earliest event time first": JaaS does not
 * guarantee delivery order, so an event may arrive (and be stored) after a later one. Processing is
 * idempotent per event and never rewrites or deletes the inbox row.</p>
 */
@Component
public class JaasWebhookProcessingScheduler {

    private static final Logger log = LoggerFactory.getLogger(JaasWebhookProcessingScheduler.class);

    private final JaasWebhookEventRepository repository;
    private final JaasWebhookClaimService claimService;
    private final JaasWebhookEventProcessor processor;
    private final JaasProperties properties;
    private final Clock clock;

    public JaasWebhookProcessingScheduler(JaasWebhookEventRepository repository,
                                          JaasWebhookClaimService claimService,
                                          JaasWebhookEventProcessor processor,
                                          JaasProperties properties, Clock clock) {
        this.repository = repository;
        this.claimService = claimService;
        this.processor = processor;
        this.properties = properties;
        this.clock = clock;
    }

    /** Polls the due events; the interval and the first delay are configurable. */
    @Scheduled(fixedDelayString = "${hamyar.jaas.webhook-processing-interval-ms:30000}",
            initialDelayString = "${hamyar.jaas.webhook-processing-initial-delay-ms:60000}")
    public void processPendingEvents() {
        recoverAbandoned();

        int batchSize = Math.max(1, properties.getWebhookProcessingBatchSize());
        List<Long> due = repository.findDueIds(JaasWebhookEventStatus.PENDING, clock.instant(),
                PageRequest.of(0, batchSize));
        for (Long id : due) {
            Optional<String> claim = claimService.claim(id);
            if (claim.isEmpty()) {
                // Another worker took it, or it is no longer due.
                continue;
            }
            try {
                processor.process(id, claim.get());
            } catch (RuntimeException exception) {
                log.warn("jaas webhook event {} could not be processed: {}", id,
                        exception.getClass().getSimpleName());
                recordFailure(id, claim.get());
            }
        }
    }

    /** A crash or restart must not park events, so stale claims are handled before the work list. */
    private void recoverAbandoned() {
        try {
            claimService.recoverAbandoned();
        } catch (RuntimeException exception) {
            log.warn("jaas webhook claim recovery failed: {}", exception.getClass().getSimpleName());
        }
    }

    /** The failed attempt must be recorded even when the database rejected the processing itself. */
    private void recordFailure(Long id, String claimToken) {
        try {
            claimService.recordFailure(id, claimToken);
        } catch (RuntimeException exception) {
            log.warn("jaas webhook attempt of {} could not be recorded: {}", id,
                    exception.getClass().getSimpleName());
        }
    }
}
