package ir.ArkByte.hamyar.admin.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus;

/** Review row of the admin moderation queue (API 3.7.7). */
@Schema(description = "Review row of the admin moderation queue.")
public record AdminReviewSummaryResponse(
        @Schema(description = "Review id.", example = "77", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Appointment the review belongs to.", example = "501",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long appointmentId,
        @Schema(description = "Reviewed doctor's id.", example = "12",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long doctorId,
        @Schema(description = "Reviewed doctor's display name.", example = "دکتر مریم احمدی",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String doctorName,
        @Schema(description = "Author's user id.", example = "41",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long patientId,
        @Schema(description = "Author's display name.", example = "سارا محمدی",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String patientName,
        @Schema(description = "Score from 1 to 5.", example = "5", minimum = "1", maximum = "5",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Integer rating,
        @Schema(description = "Free-text comment; null when none was written.",
                example = "برخورد بسیار خوب و توضیحات کامل بود.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String comment,
        @Schema(description = "Current moderation status.", example = "PENDING",
                requiredMode = Schema.RequiredMode.REQUIRED)
        ReviewModerationStatus moderationStatus,
        @Schema(description = "Moment the review was created.", example = "2026-11-02T18:30:00Z",
                format = "date-time", requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt,
        @Schema(description = "Moment an admin approved or rejected the review; null while pending.",
                example = "2026-11-03T09:15:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant moderatedAt,
        @Schema(description = "Admin who moderated the review; null while pending.",
                example = "1", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long moderatorId,
        @Schema(description = "Display name of the moderating admin; null while pending.",
                example = "مدیر سامانه", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String moderatorName) {
}
