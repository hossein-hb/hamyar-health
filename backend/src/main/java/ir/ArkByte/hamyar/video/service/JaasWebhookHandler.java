package ir.ArkByte.hamyar.video.service;

import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;

/**
 * One step of the inbox processing, per JaaS event type.
 *
 * <p>Implementations are Spring beans and are picked by their {@link #supports(String)} answer; the
 * processor runs a handler inside its own transaction, together with the status update, so a handler
 * that finishes its work cannot be marked successful without that work being committed. There is no
 * implementation yet: the mapping of rooms to appointments and the attendance derivation belong to a
 * later task, and until then every event ends as {@code IGNORED}.</p>
 *
 * <p>A handler must be safe to run again for the same event: a stale claim is recovered and the event
 * is processed a second time when a worker died after the commit but before the acknowledgement.</p>
 */
public interface JaasWebhookHandler {

    /** True when this handler owns the given JaaS event type, for example {@code PARTICIPANT_JOINED}. */
    boolean supports(String eventType);

    /**
     * Applies the event.
     *
     * @return {@link JaasWebhookEventStatus#PROCESSED} when the event was applied, or
     *         {@link JaasWebhookEventStatus#IGNORED} when it is well formed but not relevant here
     * @throws RuntimeException when this attempt failed; the event returns to the queue and is
     *                          retried until its attempt budget is spent
     */
    JaasWebhookEventStatus handle(JaasWebhookEvent event);
}
