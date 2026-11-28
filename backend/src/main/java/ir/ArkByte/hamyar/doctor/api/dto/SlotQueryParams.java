package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import jakarta.validation.constraints.AssertTrue;

/** Query parameters of GET /doctors/{id}/slots and GET /doctors/me/slots (API 3.4.4, 3.4.11). */
@Schema(description = "Query parameters of `GET /doctors/{id}/slots` and "
        + "`GET /doctors/me/slots`.")
public record SlotQueryParams(
        @Schema(description = "First day of the window (inclusive); defaults to today.",
                example = "2026-11-09", format = "date",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        LocalDate from,
        @Schema(description = "Last day of the window (inclusive); defaults to 14 days after "
                + "`from`.", example = "2026-11-23", format = "date",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        LocalDate to,
        @Schema(description = "Only slots of this delivery mode; a `BOTH` slot matches either "
                + "value.", example = "VIRTUAL", allowableValues = {"IN_PERSON", "VIRTUAL"},
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        ConsultationType sessionType) {

    /** An inverted window is a client error, not an empty result (422 VAL-010). */
    @AssertTrue(message = "from must not be after to")
    @JsonIgnore
    public boolean isRangeOrdered() {
        return from == null || to == null || !from.isAfter(to);
    }
}
