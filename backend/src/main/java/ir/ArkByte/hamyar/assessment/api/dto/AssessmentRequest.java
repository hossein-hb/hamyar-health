package ir.ArkByte.hamyar.assessment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /assessments (API 4.1.1). */
@Schema(description = "Body of `POST /assessments`.")
public record AssessmentRequest(
        @Schema(description = "Free-text description of the symptoms.", example = "سردرد شدید و "
                + "تهوع از دیشب.", minLength = 1, maxLength = 2000,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 2000) String text) {
}
