package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.ReviewModerationStatus;

/** Public approved review of a doctor (API 4.3.3). Deliberately carries no patient identity. */
@Schema(description = "Public approved review of a doctor. Deliberately carries no patient "
        + "identity.")
public record ReviewResponse(
        @Schema(description = "Review id.", example = "77", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Score from 1 to 5.", example = "5", minimum = "1", maximum = "5",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Short rating,
        @Schema(description = "Free-text comment; null when none was written.",
                example = "برخورد بسیار خوب و توضیحات کامل بود.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String comment,
        @Schema(description = "Moderation status; new reviews are PENDING.", example = "PENDING",
                requiredMode = Schema.RequiredMode.REQUIRED)
        ReviewModerationStatus moderationStatus,
        @Schema(description = "Moment the review was created.", example = "2026-11-02T18:30:00Z",
                format = "date-time", requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt) {
}
