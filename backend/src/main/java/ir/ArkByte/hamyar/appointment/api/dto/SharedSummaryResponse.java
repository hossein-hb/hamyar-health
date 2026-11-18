package ir.ArkByte.hamyar.appointment.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

import ir.ArkByte.hamyar.assessment.api.dto.SuggestedSpecialtyResponse;

/**
 * Assessment summary the patient consented to share with the doctor (API 3.5; read by
 * GET /doctors/me/appointments/{id}/patient-summary). Field set assumed from the assessment DTO.
 */
public record SharedSummaryResponse(
        Long assessmentId,
        String symptomText,
        SuggestedSpecialtyResponse suggestedSpecialty,
        @JsonProperty("isEmergency") boolean isEmergency,
        Instant createdAt) {
}
