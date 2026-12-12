package ir.ArkByte.hamyar.appointment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.user.domain.RoleName;

/**
 * Attendance of one party of a virtual visit (P2-08).
 *
 * <p>It carries no user id, no JaaS identifier, no JWT and no webhook data. The party is named by its
 * role in the appointment, and the person is whoever holds that role in the appointment row.</p>
 *
 * <p>An absent value is {@code null}, never zero:
 * {@code firstJoinAt} and {@code lastLeaveAt} are {@code null} when no valid completed connection
 * exists, and {@code attendancePercentage} is {@code null} when the scheduled duration is not
 * usable. {@code attendedDurationSeconds} is zero both for a zero-length connection and for no
 * connection at all, and {@code connectionCount} tells the two apart.</p>
 */
@Schema(description = "Attendance of one party of a virtual visit.")
public record AttendanceParticipantResponse(
        @Schema(description = "Role in this appointment.", example = "DOCTOR",
                allowableValues = {"DOCTOR", "PATIENT"}, requiredMode = Schema.RequiredMode.REQUIRED)
        RoleName role,
        @Schema(description = "Earliest valid join of this participant (ISO-8601, UTC); null when " +
                "there is no valid completed connection.",
                example = "2026-12-11T10:02:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant firstJoinAt,
        @Schema(description = "Latest valid leave of this participant (ISO-8601, UTC); null when " +
                "there is no valid completed connection.",
                example = "2026-12-11T10:40:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant lastLeaveAt,
        @Schema(description = "Union of the valid connection intervals, in seconds. Overlapping " +
                "connections count once and gaps count not at all.",
                example = "2100", requiredMode = Schema.RequiredMode.REQUIRED)
        long attendedDurationSeconds,
        @Schema(description = "`attendedDurationSeconds / scheduledDuration` as a percentage, two " +
                "decimals, not capped at 100. Null when the scheduled duration is not usable.",
                example = "77.78", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal attendancePercentage,
        @Schema(description = "Stored connections of this participant, including the ones that " +
                "could not be counted.", example = "2", requiredMode = Schema.RequiredMode.REQUIRED)
        int connectionCount,
        @Schema(description = "Connections with both timestamps and a leave not earlier than the " +
                "join.", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        int completeConnectionCount,
        @Schema(description = "Connections without a leave; their duration is unknown.",
                example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        int openConnectionCount,
        @Schema(description = "Connections without a join; no join time is invented.",
                example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
        int unknownJoinConnectionCount,
        @Schema(description = "Connections whose leave is earlier than their join; they are not " +
                "counted.", example = "0", requiredMode = Schema.RequiredMode.REQUIRED)
        int invalidConnectionCount) {
}
