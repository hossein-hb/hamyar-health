package ir.ArkByte.hamyar.assessment.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

/** One AI assessment of the user's own history (API 4.1). */
@Schema(description = "One AI assessment of the user's own history.")
public record AssessmentResponse(
        @Schema(description = "Assessment id.", example = "900",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Symptom text the user submitted.",
                example = "سردرد شدید و تهوع از دیشب.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String text,
        @Schema(description = "Specialty suggested by the engine; null when none was suggested.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        SuggestedSpecialtyResponse suggestedSpecialty,
        @Schema(description = "Whether the text indicates a possible emergency.",
                example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("isEmergency") boolean isEmergency,
        @Schema(description = "Warning shown to the user for an emergency; null otherwise.",
                example = "لطفاً فوراً با اورژانس تماس بگیرید.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String emergencyMessage,
        @Schema(description = "Medical disclaimer attached to every assessment.",
                example = "این نتیجه جایگزین معاینه پزشک نیست.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String disclaimer,
        @Schema(description = "Recommended next step.", example = "BOOK_APPOINTMENT",
                allowableValues = {"BOOK_APPOINTMENT", "EMERGENCY_CARE", "NONE"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        NextStepSuggestion nextStepSuggestion,
        @Schema(description = "Usefulness rating the user gave (1 to 5); null until rated.",
                example = "4", minimum = "1", maximum = "5",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Short usefulnessRating,
        @Schema(description = "Moment the assessment was created.",
                example = "2026-11-10T20:05:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt) {
}
