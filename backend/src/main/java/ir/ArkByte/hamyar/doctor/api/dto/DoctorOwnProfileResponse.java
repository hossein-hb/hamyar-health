package ir.ArkByte.hamyar.doctor.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;

/** Profile of the logged-in doctor: public fields plus verification and contact data (API 3.4.7). */
@Schema(description = "Profile of the signed-in doctor: the public fields plus the data only its "
        + "owner sees.")
public record DoctorOwnProfileResponse(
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
        @Schema(description = "Always null in this projection; distance is only computed by the "
                + "nearby search.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal distanceKm,
        @Schema(description = "Account e-mail.", example = "doctor@example.com", format = "email",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String email,
        @Schema(description = "Medical license number (immutable).", example = "123456",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String licenseNumber,
        @Schema(description = "Admin verification state; only `VERIFIED` doctors are searchable and "
                + "may publish slots.", example = "PENDING", allowableValues = {"PENDING", "VERIFIED",
                "REJECTED"}, requiredMode = Schema.RequiredMode.REQUIRED)
        DoctorVerificationStatus verificationStatus,
        @Schema(description = "Instant of the approval, null while not verified.",
                example = "2026-11-07T10:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant verifiedAt,
        @Schema(description = "Reason given by the admin for a rejection, otherwise null.",
                example = "شماره نظام پزشکی قابل تایید نبود",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String rejectionReason,
        @Schema(description = "Clinic latitude.", example = "35.7000",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal latitude,
        @Schema(description = "Clinic longitude.", example = "51.4000",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        BigDecimal longitude,
        @Schema(description = "Structured clinic address.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        AddressResponse address) {
}
