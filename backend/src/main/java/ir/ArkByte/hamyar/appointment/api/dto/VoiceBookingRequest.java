package ir.ArkByte.hamyar.appointment.api.dto;

import jakarta.validation.constraints.Size;

/**
 * Body of POST /voice-assistant/appointments (API 3.6.1), text variant. The multipart audio
 * variant carries no JSON body, so the service accepts either text or an uploaded file.
 */
public record VoiceBookingRequest(
        @Size(max = 1000) String text) {
}
