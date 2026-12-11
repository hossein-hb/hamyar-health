package ir.ArkByte.hamyar.video.domain;

/**
 * State of one stored webhook event (table {@code jaas_webhook_events}).
 *
 * <p>{@link #PENDING} and {@link #PROCESSING} are the queue: an event waits, then one worker owns it
 * for exactly one attempt. {@link #PROCESSED}, {@link #FAILED} and {@link #IGNORED} are final and
 * always carry {@code processed_at}; only {@link #FAILED} means the attempt budget was spent.</p>
 */
public enum JaasWebhookEventStatus {

    /** Verified and stored, waiting for a processing attempt. */
    PENDING,
    /** Claimed by one worker for one attempt; {@code claim_token} and {@code claimed_at} are set. */
    PROCESSING,
    /** Applied; the derived rows are up to date. */
    PROCESSED,
    /** Every allowed attempt failed, or the claim was abandoned for the last time. Terminal. */
    FAILED,
    /** Nothing to apply: an unknown event type, or one that no handler owns yet. Terminal. */
    IGNORED
}
