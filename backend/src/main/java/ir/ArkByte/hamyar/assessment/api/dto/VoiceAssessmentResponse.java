package ir.ArkByte.hamyar.assessment.api.dto;

/** Result of POST /assessments/voice: the transcript plus the persisted assessment (API 4.1.2). */
public record VoiceAssessmentResponse(
        String transcript,
        AssessmentResponse assessment) {
}
