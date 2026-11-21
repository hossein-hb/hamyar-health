package ir.ArkByte.hamyar.assessment.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Body of POST /assessments/{id}/feedback (API 4.1.6). */
public record AssessmentFeedbackRequest(
        @NotNull @Min(1) @Max(5) Integer rating) {
}
