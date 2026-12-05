package ir.ArkByte.hamyar.assessment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Result of POST /assessments/voice: the transcript plus the persisted assessment (API 4.1.2). */
@Schema(description = "Result of `POST /assessments/voice`: transcript plus the persisted "
        + "assessment.")
public record VoiceAssessmentResponse(
        @Schema(description = "Speech-to-text transcript of the uploaded audio.",
                example = "از دیشب سردرد شدید دارم.", requiredMode = Schema.RequiredMode.REQUIRED)
        String transcript,
        @Schema(description = "Assessment created from the transcript.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        AssessmentResponse assessment) {
}
