package ir.ArkByte.hamyar.assessment.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /assessments (API 4.1.1). */
public record AssessmentRequest(
        @NotBlank @Size(max = 2000) String text) {
}
