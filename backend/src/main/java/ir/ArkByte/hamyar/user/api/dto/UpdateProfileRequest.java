package ir.ArkByte.hamyar.user.api.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of PUT /users/me (API 2.1.6). Email and role are immutable. */
@Schema(description = "Body of `PUT /users/me`. E-mail, role and national id are immutable.")
public record UpdateProfileRequest(
        @Schema(description = "Full name.", example = "علی رضایی", maxLength = 100,
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 100) String fullName,
        @Schema(description = "Mobile number, `0` followed by 10 digits. `null` clears it.",
                example = "09121234567", pattern = "^0\\d{10}$",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Pattern(regexp = "^0\\d{10}$",
                message = "شماره تماس باید ۱۱ رقم و با ۰ شروع شود؛ مانند ۰۹۱۲۳۴۵۶۷۸۹") String phone,
        @Schema(description = "Birth date in the past. `null` clears it.", example = "1955-03-12",
                format = "date", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Past LocalDate birthDate) {
}
