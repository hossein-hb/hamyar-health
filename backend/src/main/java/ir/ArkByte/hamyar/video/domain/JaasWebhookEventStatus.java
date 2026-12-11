package ir.ArkByte.hamyar.video.domain;

/**
 * State of one stored webhook event (table {@code jaas_webhook_events}).
 *
 * <p>{@link #PENDING} is the only state this task writes. The others exist so the mapping task can
 * move a row on without a schema change.</p>
 */
public enum JaasWebhookEventStatus {

    /** Verified and stored, not yet mapped to an appointment. */
    PENDING,
    /** Mapped; the derived attendance rows are up to date. */
    PROCESSED,
    /** Could not be mapped or applied; {@code error_code} says why. */
    FAILED,
    /** Verified but not relevant to any appointment of this installation. */
    IGNORED
}
