package ir.ArkByte.hamyar.ticket.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Body of `POST /admin/tickets/{id}/messages`: an administrator reply.")
public record ReplyTicketRequest(
        @NotBlank
        @Size(max = 2000)
        @Schema(description = "Reply text, trimmed, 1 to 2000 characters.", example = "موضوع بررسی شد و مبلغ به حساب شما برگشت.")
        String message) {

    public ReplyTicketRequest {
        message = message == null ? null : message.trim();
    }
}
