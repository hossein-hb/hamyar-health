package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Processing state of the JaaS webhook events of one visit (P2-09).
 *
 * <p>It explains the report status: a visit whose events are still queued, in progress, waiting for a
 * retry or failed for good is reported as incomplete until the queue settles. The payload carries
 * counts only. No event id, no raw body, no room, no signature and no secret is exposed, and no
 * per-event value can be read from it.</p>
 *
 * <p>An event that ended as {@code IGNORED} is counted here and does not make the report
 * incomplete: nothing was to be applied. {@code retryWaitingCount} is the part of the queue that
 * already failed one attempt and waits for the next one.</p>
 */
@Schema(description = "Processing state of the webhook events of one visit; counts only.")
public record AttendanceWebhookStateResponse(
        @Schema(description = "Events of the visit that wait for their first attempt.",
                example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
        long pendingCount,
        @Schema(description = "Events of the visit that one worker owns right now.",
                example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
        long processingCount,
        @Schema(description = "Events of the visit that failed an attempt and wait for the next one.",
                example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
        long retryWaitingCount,
        @Schema(description = "Events of the visit that spent every attempt; they are never applied.",
                example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
        long failedCount,
        @Schema(description = "Events of the visit that were applied.", example = "5",
                requiredMode = Schema.RequiredMode.REQUIRED)
        long processedCount,
        @Schema(description = "Events of the visit that had nothing to apply and are final.",
                example = "2", requiredMode = Schema.RequiredMode.REQUIRED)
        long ignoredCount) {
}
