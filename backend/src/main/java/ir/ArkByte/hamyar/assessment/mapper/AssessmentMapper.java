package ir.ArkByte.hamyar.assessment.mapper;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.assessment.api.dto.AssessmentRequest;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentResponse;
import ir.ArkByte.hamyar.assessment.api.dto.NextStepSuggestion;
import ir.ArkByte.hamyar.assessment.api.dto.SuggestedSpecialtyResponse;
import ir.ArkByte.hamyar.assessment.api.dto.VoiceAssessmentResponse;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.assessment.domain.AssessmentEngine;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.user.domain.User;

/**
 * Stateless mappings of {@link AiAssessment}.
 *
 * <p>Computed values are explicit parameters: the emergency message and the disclaimer text are
 * supplied by the service (NFR-03). The next step is derived from the assessment itself:
 * EMERGENCY_CARE when emergency is set, BOOK_APPOINTMENT when a specialty was suggested, else NONE.
 *
 * <p>Requires fetched: {@code assessment.recommendedSpecialty}.
 */
@Component
public class AssessmentMapper {

    /** Assessment projection of the user's own history. */
    public AssessmentResponse toResponse(AiAssessment assessment, String emergencyMessage,
                                         String disclaimer) {
        Specialty specialty = assessment.getRecommendedSpecialty();
        SuggestedSpecialtyResponse suggested = specialty == null ? null
                : new SuggestedSpecialtyResponse(specialty.getId(), specialty.getName());

        NextStepSuggestion nextStep;
        if (assessment.isEmergency()) {
            nextStep = NextStepSuggestion.EMERGENCY_CARE;
        } else if (specialty != null) {
            nextStep = NextStepSuggestion.BOOK_APPOINTMENT;
        } else {
            nextStep = NextStepSuggestion.NONE;
        }

        return new AssessmentResponse(
                assessment.getId(),
                assessment.getSymptomText(),
                suggested,
                assessment.isEmergency(),
                emergencyMessage,
                disclaimer,
                nextStep,
                assessment.getUsefulnessRating(),
                assessment.getCreatedAt());
    }

    /** Pairs a speech-to-text transcript with the assessment it produced (API 4.1.2). */
    public VoiceAssessmentResponse toVoiceAssessment(String transcript, AiAssessment assessment,
                                                     String emergencyMessage, String disclaimer) {
        return new VoiceAssessmentResponse(transcript,
                toResponse(assessment, emergencyMessage, disclaimer));
    }

    /**
     * Builds a new assessment.
     *
     * @param engine             which engine produced it (ERD D33)
     * @param suggestedSpecialty the recommended specialty, or null when none matched
     * @param isEmergency        the warning-sign result
     */
    public AiAssessment toNewAssessment(AssessmentRequest request, User user,
                                        AssessmentEngine engine, Specialty suggestedSpecialty,
                                        boolean isEmergency) {
        AiAssessment assessment = new AiAssessment(user, request.text(), engine);
        assessment.setRecommendedSpecialty(suggestedSpecialty);
        assessment.setEmergency(isEmergency);
        return assessment;
    }
}
