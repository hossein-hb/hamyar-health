package ir.ArkByte.hamyar.appointment.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of POST /appointments/{id}/review (API 4.3.2). */
@Schema(description = "Body of `POST /appointments/{id}/review`.")
public record CreateReviewRequest(
        @Schema(description = "Score from 1 to 5.", example = "5", minimum = "1", maximum = "5",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1) @Max(5) Integer rating,
        @Schema(description = "Optional free-text comment.", example = "برخورد بسیار خوب و "
                + "توضیحات کامل بود.", maxLength = 2000,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 2000) String comment) {
}
