package ir.ArkByte.hamyar.assessment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Body of POST /assessments/{id}/feedback (API 4.1.6). */
@Schema(description = "Body of `POST /assessments/{id}/feedback`.")
public record AssessmentFeedbackRequest(
        @Schema(description = "How useful the assessment was, from 1 (not useful) to 5 (very "
                + "useful).", example = "4", minimum = "1", maximum = "5",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1) @Max(5) Integer rating) {
}
