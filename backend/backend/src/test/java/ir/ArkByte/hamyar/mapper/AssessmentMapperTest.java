package ir.ArkByte.hamyar.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.assessment.api.dto.AssessmentRequest;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentResponse;
import ir.ArkByte.hamyar.assessment.api.dto.NextStepSuggestion;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.assessment.domain.AssessmentEngine;
import ir.ArkByte.hamyar.assessment.mapper.AssessmentMapper;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

class AssessmentMapperTest {

    private static final String DISCLAIMER = "این ارزیابی جایگزین تشخیص پزشک نیست.";
    private static final String EMERGENCY = "لطفاً با اورژانس ۱۱۵ تماس بگیرید.";

    private final AssessmentMapper mapper = new AssessmentMapper();
    private final User user = TestFixtures.user(42L, RoleName.PATIENT);
    private final Specialty specialty = TestFixtures.specialty(4, "قلب و عروق");

    @Test
    void emergencyAssessmentSuggestsEmergencyCare() {
        AiAssessment assessment = TestFixtures.assessment(77L, user, specialty);

        AssessmentResponse response = mapper.toResponse(assessment, EMERGENCY, DISCLAIMER);

        assertTrue(response.isEmergency());
        assertEquals(EMERGENCY, response.emergencyMessage());
        assertEquals(DISCLAIMER, response.disclaimer());
        assertEquals(NextStepSuggestion.EMERGENCY_CARE, response.nextStepSuggestion());
        assertNotNull(response.suggestedSpecialty());
        assertEquals(4, response.suggestedSpecialty().specialtyId());
        assertEquals((short) 4, response.usefulnessRating());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void nonEmergencyAssessmentWithSpecialtySuggestsBooking() {
        AiAssessment assessment = TestFixtures.assessment(77L, user, specialty);
        assessment.setEmergency(false);

        AssessmentResponse response = mapper.toResponse(assessment, null, DISCLAIMER);

        assertEquals(NextStepSuggestion.BOOK_APPOINTMENT, response.nextStepSuggestion());
        assertNull(response.emergencyMessage());
    }

    @Test
    void assessmentWithoutSpecialtySuggestsNothing() {
        AiAssessment assessment = TestFixtures.assessment(77L, user, null);
        assessment.setEmergency(false);
        assessment.setUsefulnessRating(null);

        AssessmentResponse response = mapper.toResponse(assessment, null, DISCLAIMER);

        assertEquals(NextStepSuggestion.NONE, response.nextStepSuggestion());
        assertNull(response.suggestedSpecialty());
        assertNull(response.usefulnessRating());
        assertNotNull(response.text());
        assertNotNull(response.createdAt());
    }

    @Test
    void newAssessmentFillsEveryMandatoryField() {
        AssessmentRequest request = new AssessmentRequest("درد قفسه سینه");

        AiAssessment assessment = mapper.toNewAssessment(request, user, AssessmentEngine.RULE_BASED,
                specialty, true);

        assertSame(user, assessment.getUser());
        assertEquals("درد قفسه سینه", assessment.getSymptomText());
        assertEquals(AssessmentEngine.RULE_BASED, assessment.getEngine());
        assertSame(specialty, assessment.getRecommendedSpecialty());
        assertTrue(assessment.isEmergency());
    }

    @Test
    void voiceAssessmentPairsTheTranscriptWithTheAssessment() {
        AiAssessment assessment = TestFixtures.assessment(77L, user, specialty);

        var response = mapper.toVoiceAssessment("درد قفسه سینه", assessment, EMERGENCY, DISCLAIMER);

        assertEquals("درد قفسه سینه", response.transcript());
        assertEquals(77L, response.assessment().id());
    }

    @Test
    void mapperHoldsNoPersistenceInfrastructure() {
        TestFixtures.assertNoPersistenceFields(AssessmentMapper.class);
    }
}
