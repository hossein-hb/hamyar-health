package ir.ArkByte.hamyar.ticket.api.dto;

import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Body of `POST /tickets`: a new support ticket of a patient or a doctor.")
public record CreateTicketRequest(
        @NotNull
        @Schema(description = "Ticket category.", example = "WALLET_TRANSACTION")
        TicketCategory category,
        @NotNull
        @Schema(description = "Issue type that matches the category and the caller role.",
                example = "FAILED_WITHDRAWAL")
        TicketIssueType issueType,
        @NotBlank
        @Size(max = 150)
        @Schema(description = "Short title, trimmed, 1 to 150 characters.", example = "برداشت ناموفق")
        String subject,
        @NotBlank
        @Size(min = 10, max = 2000)
        @Schema(description = "Full description, trimmed, 10 to 2000 characters.",
                example = "مبلغ از حساب کم شد ولی برداشت انجام نشد.")
        String description,
        @Schema(description = "Optional wallet transaction of the patient; only for WALLET_TRANSACTION.",
                example = "41")
        Long walletTransactionId,
        @Schema(description = "Optional doctor financial transaction of the doctor; only for "
                + "WALLET_TRANSACTION.", example = "61")
        Long doctorFinancialTransactionId,
        @Schema(description = "Appointment of the caller; required only for APPOINTMENT_SESSION.",
                example = "502")
        Long appointmentId) {

    /** Trims the free-text fields before bean validation measures their length. */
    public CreateTicketRequest {
        subject = subject == null ? null : subject.trim();
        description = description == null ? null : description.trim();
    }
}
