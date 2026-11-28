package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import ir.ArkByte.hamyar.assessment.api.dto.SuggestedSpecialtyResponse;

/**
 * Assessment summary the patient consented to share with the doctor (API 3.5; read by
 * GET /doctors/me/appointments/{id}/patient-summary). Field set assumed from the assessment DTO.
 */
@Schema(description = "Assessment summary the patient consented to share with the doctor.")
public record SharedSummaryResponse(
        @Schema(description = "Shared assessment id.", example = "900",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long assessmentId,
        @Schema(description = "Symptom text the patient submitted.",
                example = "سردرد شدید و تهوع از دیشب.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String symptomText,
        @Schema(description = "Specialty suggested by the assessment; null when none.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        SuggestedSpecialtyResponse suggestedSpecialty,
        @Schema(description = "Whether the assessment was flagged as an emergency.",
                example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("isEmergency") boolean isEmergency,
        @Schema(description = "Moment the assessment was created.",
                example = "2026-11-10T20:05:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt) {
}
