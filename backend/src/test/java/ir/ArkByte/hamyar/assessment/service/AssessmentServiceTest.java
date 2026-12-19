package ir.ArkByte.hamyar.assessment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import ir.ArkByte.hamyar.appointment.service.BookingProposalService;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentRequest;
import ir.ArkByte.hamyar.assessment.api.dto.AssessmentResponse;
import ir.ArkByte.hamyar.assessment.api.dto.NextStepSuggestion;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.assessment.mapper.AssessmentMapper;
import ir.ArkByte.hamyar.assessment.repository.AiAssessmentRepository;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.integration.SpeechToTextClient;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.doctor.service.SpecialtyResolver;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

class AssessmentServiceTest {

    private static final long USER_ID = 4L;
    private static final long ASSESSMENT_ID = 77L;

    private AiAssessmentRepository assessmentRepository;
    private UserRepository userRepository;
    private SpecialtyRepository specialtyRepository;
    private Specialty cardiology;
    private Specialty neurology;
    private Specialty dermatology;
    private User patient;
    private AssessmentService service;

    @BeforeEach
    void setUp() {
        assessmentRepository = mock(AiAssessmentRepository.class);
        userRepository = mock(UserRepository.class);
        specialtyRepository = mock(SpecialtyRepository.class);
        patient = TestFixtures.user(USER_ID, RoleName.PATIENT);
        cardiology = TestFixtures.specialty(3, "قلب و عروق");
        neurology = TestFixtures.specialty(4, "مغز و اعصاب");
        dermatology = TestFixtures.specialty(5, "پوست و مو");
        when(specialtyRepository.findAllByOrderByNameAsc())
                .thenReturn(List.of(cardiology, neurology, dermatology));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(patient));
        when(assessmentRepository.save(any(AiAssessment.class)))
                .thenAnswer(call -> call.getArgument(0));
        service = serviceWith(new RuleBasedSymptomAnalyzer());
    }

    private AssessmentService serviceWith(SymptomAnalyzer analyzer) {
        return new AssessmentService(assessmentRepository, userRepository,
                new SpecialtyResolver(specialtyRepository), new AssessmentMapper(), analyzer,
                mock(SpeechToTextClient.class), mock(BookingProposalService.class),
                mock(AuditService.class));
    }

    @Test
    @DisplayName("submitting symptoms persists and returns the mapped Persian specialty")
    void createPersistsAndReturnsMappedSpecialty() {
        AssessmentResponse response = service.create(USER_ID,
                new AssessmentRequest("از دیشب سرم درد می‌کند و سرگیجه دارم"));

        ArgumentCaptor<AiAssessment> saved = ArgumentCaptor.forClass(AiAssessment.class);
        verify(assessmentRepository).save(saved.capture());
        assertSame(neurology, saved.getValue().getRecommendedSpecialty());
        assertEquals("مغز و اعصاب", saved.getValue().getRecommendedSpecialty().getName());
        assertEquals(4, saved.getValue().getRecommendedSpecialty().getId());
        assertEquals(NextStepSuggestion.BOOK_APPOINTMENT, response.nextStepSuggestion());
        assertEquals(4, response.suggestedSpecialty().specialtyId());
        assertEquals("مغز و اعصاب", response.suggestedSpecialty().name());
    }

    @Test
    @DisplayName("representative symptoms map to the correct Persian specialty and id")
    void representativeSymptomsMapToSpecialties() {
        AssessmentResponse heart = service.create(USER_ID,
                new AssessmentRequest("قلبم تپش داره و فشار خونم بالاست"));
        AssessmentResponse skin = service.create(USER_ID,
                new AssessmentRequest("پوستم جوش زده و خارش داره"));

        assertEquals(3, heart.suggestedSpecialty().specialtyId());
        assertEquals("قلب و عروق", heart.suggestedSpecialty().name());
        assertEquals(5, skin.suggestedSpecialty().specialtyId());
        assertEquals("پوست و مو", skin.suggestedSpecialty().name());
    }

    @Test
    @DisplayName("persisted specialty is returned again when the patient revisits the assessment")
    void persistedSpecialtyIsReturnedOnRetrieval() {
        AiAssessment stored = TestFixtures.assessment(ASSESSMENT_ID, patient, neurology);
        stored.setEmergency(false);
        when(assessmentRepository.findByIdAndUserId(ASSESSMENT_ID, USER_ID))
                .thenReturn(Optional.of(stored));

        AssessmentResponse response = service.get(USER_ID, ASSESSMENT_ID);

        assertEquals(4, response.suggestedSpecialty().specialtyId());
        assertEquals("مغز و اعصاب", response.suggestedSpecialty().name());
        assertEquals(NextStepSuggestion.BOOK_APPOINTMENT, response.nextStepSuggestion());
    }

    @Test
    @DisplayName("ambiguous and vague symptoms persist no specialty and suggest no booking")
    void ambiguousOrVagueSymptomsDoNotGuess() {
        AssessmentResponse ambiguous = service.create(USER_ID,
                new AssessmentRequest("سردرد دارم و پوستم هم جوش زده"));
        AssessmentResponse vague = service.create(USER_ID,
                new AssessmentRequest("حالم خوب نیست"));

        assertNull(ambiguous.suggestedSpecialty());
        assertEquals(NextStepSuggestion.NONE, ambiguous.nextStepSuggestion());
        assertNull(vague.suggestedSpecialty());
        assertEquals(NextStepSuggestion.NONE, vague.nextStepSuggestion());
        assertFalse(vague.isEmergency());
    }

    @Test
    @DisplayName("analyzer failure falls back to saving the text without a fabricated specialty")
    void analyzerFailureFallsBackGracefully() {
        AssessmentService failing = serviceWith(text -> {
            throw new IllegalStateException("analyzer unavailable");
        });

        AssessmentResponse response = failing.create(USER_ID,
                new AssessmentRequest("سردرد شدید دارم"));

        ArgumentCaptor<AiAssessment> saved = ArgumentCaptor.forClass(AiAssessment.class);
        verify(assessmentRepository).save(saved.capture());
        assertEquals("سردرد شدید دارم", saved.getValue().getSymptomText());
        assertNull(saved.getValue().getRecommendedSpecialty());
        assertNull(response.suggestedSpecialty());
        assertEquals(NextStepSuggestion.NONE, response.nextStepSuggestion());
        assertTrue(response.disclaimer() != null && !response.disclaimer().isBlank());
    }
}
