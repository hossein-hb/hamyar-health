package ir.ArkByte.hamyar.notification.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /contacts/opt-out (phase 4): the contact withdraws its consent. */
public record ContactOptOutRequest(
        @NotBlank @Size(max = 200) String token) {
}
