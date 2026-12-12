package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.AttendanceReportStatus;

/**
 * Attendance report of one virtual visit, returned only to its two parties (P2-08).
 *
 * <p>The report is derived from the stored JaaS events; nothing is persisted and nothing is
 * rounded beyond the percentage. Times are UTC instants in ISO-8601.</p>
 *
 * <p>{@code scheduledDurationSeconds} is {@code null} when the appointment span is not a positive
 * duration, so {@code attendancePercentage} is then {@code null} too. {@code virtualSessionId} is
 * {@code null} when the visit has no session row yet, in which case both parties are reported with
 * no connection history.</p>
 *
 * <p>{@code webhookProcessing} counts the webhook events of the visit by state, so a caller can see
 * why a report is incomplete. A visit whose events are queued, in progress, retried or finally
 * failed is incomplete until the queue settles; {@code IGNORED} events are final and acceptable.
 * The section carries counts only: no event id, no raw body, no room and no secret.</p>
 *
 * <p>{@code participants} holds the doctor and the patient, in that order. It is empty when the
 * appointment does not give one unambiguous party per role, for example when one account is both
 * sides of the visit: no summary is invented then, and every connection is reported as
 * unresolved.</p>
 */
@Schema(description = "Attendance report of one virtual visit, returned only to its two parties.")
public record AttendanceReportResponse(
        @Schema(description = "Appointment the report belongs to.", example = "501",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long appointmentId,
        @Schema(description = "Virtual session of the visit; null when it has no session row yet.",
                example = "456", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long virtualSessionId,
        @Schema(description = "Scheduled start (ISO-8601, UTC).",
                example = "2026-12-11T10:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant scheduledStartAt,
        @Schema(description = "Scheduled end (ISO-8601, UTC).",
                example = "2026-12-11T10:45:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant scheduledEndAt,
        @Schema(description = "Scheduled length in seconds; null when it is not a positive " +
                "duration.", example = "2700", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long scheduledDurationSeconds,
        @Schema(description = "How far the report can be trusted.",
                allowableValues = {"COMPLETE", "INCOMPLETE", "NOT_CALCULABLE"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        AttendanceReportStatus reportStatus,
        @Schema(description = "Connections of the visit that belong to neither party: no verified " +
                "identity, or an identity that the appointment does not confirm.",
                example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
        int unresolvedConnectionCount,
        @Schema(description = "Processing state of the webhook events of the visit; counts only.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        AttendanceWebhookStateResponse webhookProcessing,
        @Schema(description = "Attendance of the doctor and the patient, in that order.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<AttendanceParticipantResponse> participants) {
}
