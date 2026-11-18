package ir.ArkByte.hamyar.assessment.api.dto;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

/** One AI assessment of the user's own history (API 4.1). */
public record AssessmentResponse(
        Long id,
        String text,
        SuggestedSpecialtyResponse suggestedSpecialty,
        @JsonProperty("isEmergency") boolean isEmergency,
        String emergencyMessage,
        String disclaimer,
        NextStepSuggestion nextStepSuggestion,
        Short usefulnessRating,
        Instant createdAt) {
}
