package ir.ArkByte.hamyar.doctor.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /doctors/me/slots/{slotId} (API 3.4.12). Every component is optional and a
 * {@code null} value means "leave unchanged". Times and sessionType are immutable while an active
 * appointment references the slot; the service enforces that, this DTO only checks format.
 *
 * <p>{@code addressId} (a saved address of the doctor) is the preferred way to set the clinic
 * address. {@code locationAddress} is the legacy, deprecated free-text alternative; it is still
 * accepted when {@code addressId} is omitted.
 */
@Schema(description = "Body of `PUT /doctors/me/slots/{slotId}`. Every field is optional and "
        + "`null` means \"leave unchanged\".")
public record UpdateSlotRequest(
        @Schema(description = "New start (ISO-8601). Immutable while an active appointment "
                + "references the slot.", example = "2026-11-09T07:30:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant startAt,
        @Schema(description = "New end (ISO-8601); must be after `startAt` when both are sent. "
                + "Immutable while an active appointment references the slot.",
                example = "2026-11-09T08:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant endAt,
        @Schema(description = "New delivery modes of the window. Immutable while an active "
                + "appointment references the slot.", example = "VIRTUAL", allowableValues = {
                "IN_PERSON", "VIRTUAL", "BOTH"}, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        SlotSessionType sessionType,
        @Schema(description = "Saved address id of the doctor; refreshes `locationAddress` "
                + "from the address text. Null leaves the address unchanged.", example = "12",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Positive Long addressId,
        @Schema(description = "Deprecated legacy clinic address text; null leaves it unchanged.",
                example = "تهران، خیابان ولیعصر، پلاک ۱۰", maxLength = 255,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED, deprecated = true)
        @Size(max = 255) String locationAddress,
        @Schema(description = "New video room URL; an `https://` link.",
                example = "https://meet.jit.si/hamyar-345", maxLength = 500,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 500) @Pattern(regexp = "^https://.+") String meetingUrl,
        @Schema(description = "`false` closes the slot to new bookings without touching the "
                + "appointments that already reference it; `true` reopens it.", example = "false",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Boolean isOpen) {

    /** When both ends are supplied, the slot must end after it starts. */
    @AssertTrue(message = "endAt must be after startAt")
    @JsonIgnore
    public boolean isTimeRangeValid() {
        return startAt == null || endAt == null || endAt.isAfter(startAt);
    }

    /** VIRTUAL slots cannot select a saved address. */
    @AssertTrue(message = "addressId must not be provided for VIRTUAL slots")
    @JsonIgnore
    public boolean isAddressAbsentForVirtual() {
        return sessionType != SlotSessionType.VIRTUAL || addressId == null;
    }

    /** An in-person slot carries no meeting URL. */
    @AssertTrue(message = "IN_PERSON slots must not have a meetingUrl")
    @JsonIgnore
    public boolean isMeetingUrlAbsentForInPerson() {
        return sessionType != SlotSessionType.IN_PERSON || meetingUrl == null;
    }
}
