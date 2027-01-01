package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /doctors/me/slots/bulk, the recurring weekly availability generator (API 3.4.10).
 *
 * <p>IN_PERSON and BOTH use {@code addressId} (a saved address of the doctor) as the preferred
 * way to supply the clinic address. {@code locationAddress} is the legacy, deprecated free-text
 * alternative; it is still accepted when {@code addressId} is omitted.
 */
@Schema(description = "Body of `POST /doctors/me/slots/bulk`: one weekly window repeated over a "
        + "date range.")
public record BulkCreateSlotsRequest(
        @Schema(description = "Weekday of the recurring window.", example = "MON",
                allowableValues = {"MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull WeekDay dayOfWeek,
        @Schema(description = "Start time of the weekly window (`HH:mm`), local to `Asia/Tehran`.",
                example = "09:00", format = "time", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull LocalTime startTime,
        @Schema(description = "End time of the weekly window; must be after `startTime`.",
                example = "12:00", format = "time", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull LocalTime endTime,
        @Schema(description = "Delivery modes of the generated windows.", example = "IN_PERSON",
                allowableValues = {"IN_PERSON", "VIRTUAL", "BOTH"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull SlotSessionType sessionType,
        @Schema(description = "Saved address id of the doctor; preferred over the legacy "
                + "`locationAddress` for `IN_PERSON` and `BOTH`. Must be null for `VIRTUAL`.",
                example = "12", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Positive Long addressId,
        @Schema(description = "Deprecated legacy clinic address text; required for `IN_PERSON` "
                + "and `BOTH` only when `addressId` is omitted. Ignored when `addressId` is given.",
                example = "تهران، خیابان ولیعصر، پلاک ۱۰", maxLength = 255,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED, deprecated = true)
        @Size(max = 255) String locationAddress,
        @Schema(description = "Video room URL (`https://`); omit to generate one. Not allowed for "
                + "`IN_PERSON`.", example = "https://meet.jit.si/hamyar-345", maxLength = 500,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 500) @Pattern(regexp = "^https://.+") String meetingUrl,
        @Schema(description = "First day the generator may create slots on.",
                example = "2026-11-09", format = "date", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull LocalDate effectiveFrom,
        @Schema(description = "Last day the generator may create slots on; at most one year after "
                + "`effectiveFrom`. Omitted means no end.", example = "2027-02-09", format = "date",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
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

    /** IN_PERSON and BOTH visits need a physical address (addressId or legacy text). */
    @AssertTrue(message = "locationAddress or addressId is required for IN_PERSON and BOTH slots")
    @JsonIgnore
    public boolean isAddressPresent() {
        if (sessionType == null || sessionType == SlotSessionType.VIRTUAL) {
            return true;
        }
        return addressId != null || (locationAddress != null && !locationAddress.isBlank());
    }

    /** VIRTUAL slots carry neither a saved address nor a free-text address. */
    @AssertTrue(message = "VIRTUAL slots must not have addressId or locationAddress")
    @JsonIgnore
    public boolean isAddressAbsentForVirtual() {
        return sessionType != SlotSessionType.VIRTUAL
                || (addressId == null && locationAddress == null);
    }

    /** An in-person slot carries no meeting URL. */
    @AssertTrue(message = "IN_PERSON slots must not have a meetingUrl")
    @JsonIgnore
    public boolean isMeetingUrlAbsentForInPerson() {
        return sessionType != SlotSessionType.IN_PERSON || meetingUrl == null;
    }
}
