package ir.ArkByte.hamyar.reminder.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /requests/text (API 3.2.1). */
public record TextReminderRequest(
        @NotBlank @Size(max = 1000) String text) {
}
