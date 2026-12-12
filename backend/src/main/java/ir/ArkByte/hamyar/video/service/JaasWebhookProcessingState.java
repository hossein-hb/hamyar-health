package ir.ArkByte.hamyar.video.service;

/**
 * Processing state of the webhook events of one virtual session (P2-09).
 *
 * <p>It is a snapshot of the inbox at read time, never a stored value. The counts follow
 * {@link ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus}: an event is settled only when it
 * reached {@code PROCESSED}, {@code FAILED} or {@code IGNORED}. {@code PENDING} is split in two,
 * because a first wait and a retry wait are different states for an operator: an event with one or
 * more attempts behind it is waiting for its next attempt.</p>
 *
 * <p>{@code FAILED} is terminal for the queue but not acceptable for a report: the attempt budget is
 * spent, so the visit will never receive that event's data. {@code IGNORED} is terminal and
 * acceptable: nothing was to be applied, for example a room event of another installation.</p>
 *
 * <p>The types are {@code long}, so a large inbox cannot overflow a count.</p>
 */
public record JaasWebhookProcessingState(long pendingCount,
                                         long processingCount,
                                         long retryWaitingCount,
                                         long failedCount,
                                         long processedCount,
                                         long ignoredCount) {

    private static final JaasWebhookProcessingState NONE =
            new JaasWebhookProcessingState(0, 0, 0, 0, 0, 0);

    /** No event of this visit is in the inbox; used when the visit has no session at all. */
    public static JaasWebhookProcessingState none() {
        return NONE;
    }

    /** True when nothing of this visit waits for, or lost, an attempt. */
    public boolean isSettled() {
        return pendingCount == 0 && processingCount == 0 && retryWaitingCount == 0 && failedCount == 0;
    }
}
