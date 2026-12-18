package ir.ArkByte.hamyar.appointment.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * Body of POST /appointments (API 3.5.2). The appointment reminder is derived from the patient's
 * own lead-time preference instead of a per-request offset list.
 */
@Schema(description = "Body of `POST /appointments`. The appointment reminder is derived from the "
        + "patient's own lead-time preference.")
public record BookAppointmentRequest(
        @Schema(description = "Doctor to book.", example = "12",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Long doctorId,
        @Schema(description = "Slot to book; it must still be open.", example = "345",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull Long slotId,
        @Schema(description = "Requested delivery mode; defaults to the slot's single mode when "
                + "omitted.", example = "VIRTUAL", allowableValues = {"IN_PERSON", "VIRTUAL"},
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        ConsultationType sessionType,
        @Schema(description = "Assessment of the caller to share with the doctor; required when "
                + "`shareSummaryWithDoctor` is `true`.", example = "900",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long assessmentId,
        @Schema(description = "Whether the linked assessment summary is shared with the doctor. "
                + "Defaults to `false`.", example = "true",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Boolean shareSummaryWithDoctor,
        @Schema(description = "Optional patient-provided reason or note for the appointment; "
                + "trimmed and stored as null when blank.", maxLength = 500,
                example = "درد مداوم زانو بعد از ورزش.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String reason) {

    /** Keeps existing callers that do not provide a reason source-compatible. */
    public BookAppointmentRequest(Long doctorId, Long slotId, ConsultationType sessionType,
                                  Long assessmentId, Boolean shareSummaryWithDoctor) {
        this(doctorId, slotId, sessionType, assessmentId, shareSummaryWithDoctor, null);
    }

    /** Sharing a summary without linking an assessment is rejected by the database CHECK. */
    @AssertTrue(message = "assessmentId is required when shareSummaryWithDoctor is true")
    @JsonIgnore
    public boolean isShareSummaryConsistent() {
        return !Boolean.TRUE.equals(shareSummaryWithDoctor) || assessmentId != null;
    }

    /** Trimming happens before storage, so the 500-character limit applies to the trimmed reason. */
    @AssertTrue(message = "reason must be at most 500 characters")
    @JsonIgnore
    public boolean isReasonWithinLimit() {
        return reason == null || reason.trim().length() <= 500;
    }
}
