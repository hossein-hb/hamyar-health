package ir.ArkByte.hamyar.reminder.api.dto;

/** Result of POST /requests/voice: the transcript plus the persisted draft (API 3.2.2). */
public record VoiceDraftResponse(
        String transcript,
        DraftReminderResponse draft) {
}
