package ir.ArkByte.hamyar.reminder.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /requests/text (API 3.2.1). */
@Schema(description = "Body of `POST /requests/text`.")
public record TextReminderRequest(
        @Schema(description = "The request in the user's own words; it is parsed into a draft and "
                + "kept as `originalText`.",
                example = "فردا ساعت ۸ صبح ناشتا باشم برای آزمایش خون", maxLength = 1000,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 1000) String text) {
}
