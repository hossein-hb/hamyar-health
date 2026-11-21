package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import com.fasterxml.jackson.annotation.JsonIgnore;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /doctors/me/slots/bulk, the recurring weekly availability generator (API 3.4.10). */
public record BulkCreateSlotsRequest(
        @NotNull WeekDay dayOfWeek,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotNull SlotSessionType sessionType,
        @Size(max = 255) String locationAddress,
        @Size(max = 500) @Pattern(regexp = "^https://.+") String meetingUrl,
        @NotNull LocalDate effectiveFrom,
        LocalDate effectiveTo) {

    /** The weekly window must end after it starts. */
    @AssertTrue(message = "endTime must be after startTime")
    @JsonIgnore
    public boolean isTimeRangeValid() {
        return startTime == null || endTime == null || endTime.isAfter(startTime);
    }

    /** The effective range must not end before it starts. */
    @AssertTrue(message = "effectiveTo must not be before effectiveFrom")
    @JsonIgnore
    public boolean isEffectiveRangeValid() {
        return effectiveFrom == null || effectiveTo == null || !effectiveTo.isBefore(effectiveFrom);
    }

    /** IN_PERSON and BOTH visits need a physical address. */
    @AssertTrue(message = "locationAddress is required for IN_PERSON and BOTH slots")
    @JsonIgnore
    public boolean isAddressPresent() {
        if (sessionType == null || sessionType == SlotSessionType.VIRTUAL) {
            return true;
        }
        return locationAddress != null && !locationAddress.isBlank();
    }

    /** An in-person slot carries no meeting URL. */
    @AssertTrue(message = "IN_PERSON slots must not have a meetingUrl")
    @JsonIgnore
    public boolean isMeetingUrlAbsentForInPerson() {
        return sessionType != SlotSessionType.IN_PERSON || meetingUrl == null;
    }
}
