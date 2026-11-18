package ir.ArkByte.hamyar.appointment.api.dto;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Body of PUT /appointments/{id}/reminders (API 3.5.11): replaces the offset set. */
public record AppointmentRemindersRequest(
        @NotNull List<@Positive @Max(43200) Integer> offsetsMinutes,
        Boolean notifyFamily) {
}
