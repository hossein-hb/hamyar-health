package ir.ArkByte.hamyar.assistant.api.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /voice-assistant/chat: the whole conversation so far; the server keeps no state. */
@Schema(description = "Body of `POST /voice-assistant/chat`: the conversation so far, oldest first, "
        + "ending with the user's newest message.")
public record AssistantChatRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty @Size(max = 20) List<@Valid TurnRequest> history) {

    /** One message of the conversation. */
    public record TurnRequest(
            @Schema(allowableValues = {"user", "assistant"}, example = "user")
            @NotBlank @Pattern(regexp = "user|assistant") String role,
            @Schema(example = "از دیشب سردرد شدید دارم", maxLength = 1000)
            @NotBlank @Size(max = 1000) String content) {
    }
}
