package ir.ArkByte.hamyar.admin.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

/** Review row of the admin moderation queue (API 3.7.7). */
@Schema(description = "Review row of the admin moderation queue.")
public record AdminReviewSummaryResponse(
        @Schema(description = "Review id.", example = "77", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Appointment the review belongs to.", example = "501",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long appointmentId,
        @Schema(description = "Reviewed doctor's user id.", example = "12",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long doctorId,
        @Schema(description = "Author's user id.", example = "41",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long patientId,
        @Schema(description = "Score from 1 to 5.", example = "5", minimum = "1", maximum = "5",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Integer rating,
        @Schema(description = "Free-text comment; null when none was written.",
                example = "برخورد بسیار خوب و توضیحات کامل بود.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String comment,
        @Schema(description = "Whether the review is visible on the doctor's public page.",
                example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("isApproved") boolean isApproved,
        @Schema(description = "Moment the review was created.", example = "2026-11-02T18:30:00Z",
                format = "date-time", requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt) {
}
