package ir.ArkByte.hamyar.appointment.api.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Body of PUT /appointments/{id}/reminders (API 3.5.11): replaces the offset set. */
public record AppointmentRemindersRequest(
        @NotNull List<@Positive @Max(43200) Integer> offsetsMinutes,
        Boolean notifyFamily) {

    /** The same bound as the booking request, so both ways of setting offsets agree. */
    @AssertTrue(message = "at most 10 reminder offsets are allowed")
    @JsonIgnore
    public boolean isOffsetCountAllowed() {
        return offsetsMinutes == null
                || offsetsMinutes.size() <= BookAppointmentRequest.MAX_REMINDER_OFFSETS;
    }
}
