package ir.ArkByte.hamyar.reminder.api.dto;

/** Result of POST /requests/voice: the transcript plus the persisted draft (API 3.2.2). */
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Result of `POST /requests/voice`: the transcript plus the persisted draft.")
public record VoiceDraftResponse(
        @Schema(description = "What the speech-to-text step heard.",
                example = "فردا ساعت ۸ صبح ناشتا باشم برای آزمایش خون",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String transcript,
        @Schema(description = "The draft parsed from the transcript.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        DraftReminderResponse draft) {
}
