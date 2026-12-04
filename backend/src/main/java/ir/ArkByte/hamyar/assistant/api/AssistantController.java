
package ir.ArkByte.hamyar.assistant.api;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatRequest;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantReply;
import ir.ArkByte.hamyar.assistant.api.dto.SpeechRequest;
import ir.ArkByte.hamyar.assistant.service.AssistantService;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.integration.TextToSpeechClient;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.user.domain.RoleName;
import jakarta.validation.Valid;

/**
 * Booking assistant:
 * Speech recognition runs in the browser.
 * This controller handles conversation and text-to-speech only.
 * Booking itself remains in the existing appointment proposal endpoints.
 */
@RestController
@RequestMapping("/voice-assistant")
@Tag(
        name = "Voice assistant",
        description = "Booking conversation and text-to-speech."
)
public class AssistantController {

    private final AssistantService assistantService;
    private final TextToSpeechClient textToSpeechClient;

    public AssistantController(
            AssistantService assistantService,
            TextToSpeechClient textToSpeechClient) {
        this.assistantService = assistantService;
        this.textToSpeechClient = textToSpeechClient;
    }

    @Operation(
            summary = "One assistant step: follow-up question or real doctor/slot options"
    )
    @PostMapping("/chat")
    public AssistantReply chat(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Valid @RequestBody AssistantChatRequest request) {

        requirePatient(principal);
        return assistantService.chat(principal.id(), request);
    }

    @Operation(summary = "Speak a reply using text-to-speech (audio/wav)")
    @PostMapping("/speech")
    public ResponseEntity<byte[]> speech(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Valid @RequestBody SpeechRequest request) {

        requirePatient(principal);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("audio/wav"))
                .cacheControl(CacheControl.noStore())
                .body(textToSpeechClient.synthesize(request.text()));
    }

    private static void requirePatient(HamyarPrincipal principal) {
        if (!principal.hasRole(RoleName.PATIENT)) {
            throw new ForbiddenOperationException(
                    "دستیار نوبت‌دهی فقط برای بیماران در دسترس است"
            );
        }
    }
}
