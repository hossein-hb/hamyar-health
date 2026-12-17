package ir.ArkByte.hamyar.assistant.api.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.api.dto.BookingProposalResponse;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;

/** One assistant turn: what to show and speak, plus real booking options when it has found some. */
@Schema(description = "One assistant turn. `message` is shown and spoken; `proposal` and `options` are "
        + "present only when `state` is `PROPOSAL`. Nothing is booked until the proposal is confirmed.")
public record AssistantChatResponse(
        @Schema(allowableValues = {"ASK", "PROPOSAL", "NO_AVAILABILITY", "EMERGENCY"})
        State state,
        String message,
        @Schema(description = "Non-diagnostic disclaimer; always present.")
        String disclaimer,
        @Schema(description = "Draft proposal pre-filled with the first option.")
        BookingProposalResponse proposal,
        @Schema(description = "Up to three real doctor/slot options, earliest first.")
        List<AssistantOptionResponse> options,
        @Schema(description = "Processing mode of this turn: AI when Gemini answered, FALLBACK when "
                + "the deterministic rule-based flow answered.", allowableValues = {"AI", "FALLBACK"})
        Mode mode) {

    /** Kind of turn. */
    public enum State { ASK, PROPOSAL, NO_AVAILABILITY, EMERGENCY }

    /** Which processing path produced the turn. */
    public enum Mode { AI, FALLBACK }

    /** A doctor and a free slot read from the database. */
    public record AssistantOptionResponse(Long doctorId, String doctorName, String specialtyName,
                                          Long slotId, Instant startAt, Instant endAt,
                                          ConsultationType sessionType, String whenText) {
    }
}
