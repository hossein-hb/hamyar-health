package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /doctors/me/slots/{slotId} (API 3.4.12). Every component is optional and a
 * {@code null} value means "leave unchanged". Times and sessionType are immutable while an active
 * appointment references the slot; the service enforces that, this DTO only checks format.
 */
public record UpdateSlotRequest(
        Instant startAt,
        Instant endAt,
        SlotSessionType sessionType,
        @Size(max = 255) String locationAddress,
        @Size(max = 500) @Pattern(regexp = "^https://.+") String meetingUrl,
        Boolean isOpen) {

    /** When both ends are supplied, the slot must end after it starts. */
    @AssertTrue(message = "endAt must be after startAt")
    @JsonIgnore
    public boolean isTimeRangeValid() {
        return startAt == null || endAt == null || endAt.isAfter(startAt);
    }

    /** An in-person slot carries no meeting URL. */
    @AssertTrue(message = "IN_PERSON slots must not have a meetingUrl")
    @JsonIgnore
    public boolean isMeetingUrlAbsentForInPerson() {
        return sessionType != SlotSessionType.IN_PERSON || meetingUrl == null;
    }
}
