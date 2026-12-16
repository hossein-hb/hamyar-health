package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

/** Public profile of a VERIFIED doctor (API 3.4.3). */
@Schema(description = "Public profile of a VERIFIED doctor.")
public record DoctorProfileResponse(
        @Schema(description = "Doctor id.", example = "12", requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Doctor's full name.", example = "دکتر مریم احمدی",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String name,
        @Schema(description = "The doctor's specialty.", requiredMode = Schema.RequiredMode.REQUIRED)
        SpecialtyResponse specialty,
        @Schema(description = "Professional biography.", example = "متخصص قلب و عروق",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String bio,
        @Schema(description = "Legacy single-line clinic address.",
                example = "تهران، خیابان ولیعصر، پلاک ۱۰",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String clinicAddress,
        @Schema(description = "Mean rating of the approved reviews, or null without reviews.",
                example = "4.5", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal ratingAverage,
        @Schema(description = "Number of approved reviews.", example = "18",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long ratingCount,
        @Schema(description = "Whether the doctor accepts new bookings.", example = "true",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("isAcceptingBookings") boolean isAcceptingBookings,
        @Schema(description = "Distance from the searched point in kilometres; only set by "
                + "`GET /doctors/nearby`.", example = "2.4",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal distanceKm,
        @Schema(description = "Structured clinic address used by the location filters.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        AddressResponse address,
        @Schema(description = "Start of the earliest bookable window (open, in the future and "
                + "without an active appointment), or null when the doctor has none.",
                example = "2026-11-12T09:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant firstAvailableSlot,
        @Schema(description = "In-person consultation fee in whole Toman (IRT); null when not set "
                + "and in-person bookings are disabled.", example = "500000",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal inPersonFee,
        @Schema(description = "Virtual consultation fee in whole Toman (IRT); null when not set "
                + "and virtual bookings are disabled.", example = "400000",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal virtualFee,
        @Schema(description = "Currency of the consultation fees; always `IRT` (Toman).",
                example = "IRT", requiredMode = Schema.RequiredMode.REQUIRED)
        String currency) {
}
