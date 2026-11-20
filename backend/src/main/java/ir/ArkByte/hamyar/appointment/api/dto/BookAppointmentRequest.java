package ir.ArkByte.hamyar.appointment.api.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Body of POST /appointments (API 3.5.2). The reminder offsets are minutes before the visit,
 * positive and at most 43200 (30 days); the service defaults them to [1440, 60].
 */
public record BookAppointmentRequest(
        @NotNull Long doctorId,
        @NotNull Long slotId,
        ConsultationType sessionType,
        Long assessmentId,
        Boolean shareSummaryWithDoctor,
        Boolean notifyFamily,
        List<@Positive @Max(43200) Integer> reminderOffsetsMinutes) {

    /** Sharing a summary without linking an assessment is rejected by the database CHECK. */
    @AssertTrue(message = "assessmentId is required when shareSummaryWithDoctor is true")
    @JsonIgnore
    public boolean isShareSummaryConsistent() {
        return !Boolean.TRUE.equals(shareSummaryWithDoctor) || assessmentId != null;
    }

    /** At most ten offsets; each must be 1…43200 minutes before the visit (checked per element). */
    @AssertTrue(message = "at most 10 reminder offsets are allowed")
    @JsonIgnore
    public boolean isReminderOffsetCountAllowed() {
        return reminderOffsetsMinutes == null || reminderOffsetsMinutes.size() <= MAX_REMINDER_OFFSETS;
    }

    /** Maximum number of reminder offsets of one appointment. */
    public static final int MAX_REMINDER_OFFSETS = 10;
}
