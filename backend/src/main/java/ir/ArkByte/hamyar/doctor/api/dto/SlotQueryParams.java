package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnore;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import jakarta.validation.constraints.AssertTrue;

/** Query parameters of GET /doctors/{id}/slots and GET /doctors/me/slots (API 3.4.4, 3.4.11). */
public record SlotQueryParams(
        LocalDate from,
        LocalDate to,
        ConsultationType sessionType) {

    /** An inverted window is a client error, not an empty result (422 VAL-010). */
    @AssertTrue(message = "from must not be after to")
    @JsonIgnore
    public boolean isRangeOrdered() {
        return from == null || to == null || !from.isAfter(to);
    }
}
