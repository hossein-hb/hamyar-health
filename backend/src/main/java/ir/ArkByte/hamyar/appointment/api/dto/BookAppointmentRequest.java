package ir.ArkByte.hamyar.appointment.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * Body of POST /appointments (API 3.5.2). The appointment reminder is derived from the patient's
 * own lead-time preference instead of a per-request offset list.
 */
public record BookAppointmentRequest(
        @NotNull Long doctorId,
        @NotNull Long slotId,
        ConsultationType sessionType,
        Long assessmentId,
        Boolean shareSummaryWithDoctor) {

    /** Sharing a summary without linking an assessment is rejected by the database CHECK. */
    @AssertTrue(message = "assessmentId is required when shareSummaryWithDoctor is true")
    @JsonIgnore
    public boolean isShareSummaryConsistent() {
        return !Boolean.TRUE.equals(shareSummaryWithDoctor) || assessmentId != null;
    }
}
