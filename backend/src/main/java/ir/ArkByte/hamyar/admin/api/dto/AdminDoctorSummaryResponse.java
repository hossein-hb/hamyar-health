package ir.ArkByte.hamyar.admin.api.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;

/** Doctor row of the admin verification queue (API 3.7.1). */
@Schema(description = "Doctor row of the admin verification queue.")
public record AdminDoctorSummaryResponse(
        @Schema(description = "User id of the doctor.", example = "12",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Doctor's full name.", example = "دکتر مریم احمدی",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String name,
        @Schema(description = "Login e-mail of the doctor.", example = "maryam@example.com",
                format = "email", requiredMode = Schema.RequiredMode.REQUIRED)
        String email,
        @Schema(description = "Medical council licence number.", example = "IR-MD-123456",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String licenseNumber,
        @Schema(description = "Current verification state.", example = "PENDING",
                allowableValues = {"PENDING", "VERIFIED", "REJECTED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        DoctorVerificationStatus verificationStatus,
        @Schema(description = "Selected specialty.", requiredMode = Schema.RequiredMode.REQUIRED)
        SpecialtyResponse specialty,
        @Schema(description = "Short doctor biography.", example = "متخصص داخلی با ۱۰ سال سابقه.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String bio,
        @Schema(description = "Clinic address shown to patients.",
                example = "تهران، خیابان ولیعصر، پلاک ۱۰",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String clinicAddress,
        @Schema(description = "Moment the profile was verified; null while not verified.",
                example = "2026-10-01T09:15:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Instant verifiedAt,
        @Schema(description = "Admin's reason when the profile was rejected.",
                example = "تصویر مدرک پزشکی خوانا نیست.",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        String rejectionReason,
        @Schema(description = "Moment the doctor profile was created.",
                example = "2026-09-20T11:00:00Z", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant createdAt) {
}
