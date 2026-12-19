package ir.ArkByte.hamyar.assistant.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.assessment.service.RuleBasedSymptomAnalyzer;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatRequest;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatRequest.TurnRequest;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse.AssistantOptionResponse;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse.Mode;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse.State;
import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import ir.ArkByte.hamyar.common.integration.GeminiClient;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.doctor.service.SpecialtyResolver;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Fallback behaviour of the booking assistant when Gemini fails or becomes unavailable. */
@ExtendWith(MockitoExtension.class)
class AssistantServiceTest {

    private static final long PATIENT_ID = 10L;
    private static final Instant NOW = Instant.parse("2026-12-16T09:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock private GeminiClient geminiClient;
    @Mock private AssistantProposalService proposalService;
    @Mock private SpecialtyRepository specialtyRepository;

    private AssistantService service;
    private Specialty cardiology;
    private Specialty neurology;
    private Specialty dermatology;
    private Specialty orthopedics;
    private Specialty gastroenterology;
    private Specialty pediatrics;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = JsonMapper.builder().build();
        AssistantInterpreter interpreter = new AssistantInterpreter(geminiClient, mapper,
                new RuleBasedSymptomAnalyzer());
        cardiology = new Specialty("Cardiology");
        neurology = new Specialty("Neurology");
        dermatology = new Specialty("Dermatology");
        orthopedics = new Specialty("Orthopedics");
        gastroenterology = new Specialty("Gastroenterology");
        pediatrics = new Specialty("Pediatrics");
        lenient().when(specialtyRepository.findAllByOrderByNameAsc())
                .thenReturn(List.of(cardiology, neurology, dermatology, orthopedics,
                        gastroenterology, pediatrics));
        lenient().when(specialtyRepository.findByNameIgnoreCase("Neurology"))
                .thenReturn(java.util.Optional.of(neurology));
        service = new AssistantService(interpreter, proposalService, specialtyRepository,
                new SpecialtyResolver(specialtyRepository), new RuleBasedSymptomAnalyzer(), CLOCK);
    }

    private static AssistantChatRequest request(TurnRequest... turns) {
        return new AssistantChatRequest(List.of(turns));
    }

    private static TurnRequest user(String content) {
        return new TurnRequest("user", content);
    }

    private static TurnRequest assistant(String content) {
        return new TurnRequest("assistant", content);
    }

    private AssistantProposalService.Result proposalResult() {
        AssistantOptionResponse option = new AssistantOptionResponse(7L, "دکتر نمونه", "Neurology",
                99L, NOW.plusSeconds(3600), NOW.plusSeconds(5400), ConsultationType.VIRTUAL,
                "فردا، ساعت ۱۰:۰۰");
        return new AssistantProposalService.Result(null, List.of(option));
    }

    private void geminiFails() {
        lenient().when(geminiClient.chatJson(anyString(), any()))
                .thenThrow(new IntegrationUnavailableException("ارتباط با سرویس Gemini ناموفق بود"));
    }

    private void proposalSucceedsFor(Specialty specialty, ConsultationType type) {
        lenient().when(proposalService.propose(eq(PATIENT_ID), eq(specialty), eq(type),
                        any(), any(), anyString(), anyString(), any(),
                        any(AssistantProposalService.Constraints.class)))
                .thenReturn(proposalResult());
    }

    @Test
    @DisplayName("Gemini success returns AI mode and creates one proposal")
    void geminiSuccessUsesAiMode() {
        when(geminiClient.chatJson(anyString(), any())).thenReturn(
                "{\"problem\":\"سردرد\",\"specialty\":\"Neurology\",\"sessionType\":\"VIRTUAL\","
                        + "\"dayFrom\":null,\"dayTo\":null,\"question\":null}");
        proposalSucceedsFor(neurology, ConsultationType.VIRTUAL);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم و ویزیت آنلاین می‌خواهم")));

        assertEquals(State.PROPOSAL, reply.state());
        assertEquals(Mode.AI, reply.mode());
        assertNotNull(reply.options());
        verify(proposalService, times(1)).propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.VIRTUAL), any(), isNull(), eq("سردرد"), anyString(), any(),
                any(AssistantProposalService.Constraints.class));
    }

    @Test
    @DisplayName("Gemini failure falls back to the deterministic flow and still proposes once")
    void geminiFailureFallsBackAndProposesOnce() {
        geminiFails();
        proposalSucceedsFor(neurology, ConsultationType.VIRTUAL);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("از دیشب سردرد شدید دارم و ویزیت آنلاین می‌خواهم")));

        assertEquals(State.PROPOSAL, reply.state());
        assertEquals(Mode.FALLBACK, reply.mode());
        assertEquals(1, reply.options().size());
        assertTrue(reply.message().contains("نزدیک‌ترین نوبت"));
        verify(proposalService, times(1)).propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.VIRTUAL), any(), isNull(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class));
    }

    @Test
    @DisplayName("Gemini invalid response is handled the same way as any other failure")
    void invalidGeminiResponseFallsBack() {
        when(geminiClient.chatJson(anyString(), any())).thenReturn("not-a-json-body");
        proposalSucceedsFor(neurology, ConsultationType.VIRTUAL);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم ویزیت آنلاین")));

        assertEquals(State.PROPOSAL, reply.state());
        assertEquals(Mode.FALLBACK, reply.mode());
        verify(proposalService, times(1)).propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.VIRTUAL), any(), isNull(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class));
    }

    @Test
    @DisplayName("Gemini failure during an ongoing conversation keeps the earlier turns")
    void fallbackKeepsConversationStateAcrossTurns() {
        TurnRequest previousUser = user("از دیشب سردرد شدید دارم");
        TurnRequest previousAssistant = assistant("ترجیح می‌دهید ویزیت حضوری باشد یا آنلاین؟");
        TurnRequest latestUser = user("آنلاین");
        geminiFails();
        proposalSucceedsFor(neurology, ConsultationType.VIRTUAL);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(previousUser, previousAssistant, latestUser));

        assertEquals(State.PROPOSAL, reply.state());
        assertEquals(Mode.FALLBACK, reply.mode());
        ArgumentCaptor<String> problem = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> original = ArgumentCaptor.forClass(String.class);
        verify(proposalService, times(1)).propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.VIRTUAL), any(), isNull(), problem.capture(), original.capture(),
                any(), any(AssistantProposalService.Constraints.class));
        assertTrue(problem.getValue().contains("سردرد"));
        assertTrue(original.getValue().contains("سردرد"));
        assertTrue(original.getValue().contains("آنلاین"));
    }

    @Test
    @DisplayName("fallback asks for missing information and does not create a proposal yet")
    void fallbackAsksUntilSessionTypeIsKnown() {
        geminiFails();

        AssistantChatResponse first = service.chat(PATIENT_ID,
                request(user("سردرد دارم")));
        assertEquals(State.ASK, first.state());
        assertEquals(Mode.FALLBACK, first.mode());
        verify(proposalService, never()).propose(any(), any(), any(), any(), any(), any(), any(),
                any(), any());

        proposalSucceedsFor(neurology, ConsultationType.VIRTUAL);

        AssistantChatResponse second = service.chat(PATIENT_ID,
                request(user("سردرد دارم"), assistant(first.message()), user("آنلاین")));
        assertEquals(State.PROPOSAL, second.state());
        assertEquals(Mode.FALLBACK, second.mode());
        verify(proposalService, times(1)).propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.VIRTUAL), any(), isNull(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class));
    }

    @Test
    @DisplayName("symptoms select different specialties in fallback")
    void fallbackSelectsSpecialtyFromSymptoms() {
        geminiFails();
        proposalSucceedsFor(cardiology, ConsultationType.IN_PERSON);
        AssistantChatResponse heart = service.chat(PATIENT_ID,
                request(user("قلبم تپش داره و فشار خونم بالاست، حضوری")));
        assertEquals(State.PROPOSAL, heart.state());
        verify(proposalService).propose(eq(PATIENT_ID), eq(cardiology),
                eq(ConsultationType.IN_PERSON), any(), any(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class));

        proposalSucceedsFor(dermatology, ConsultationType.IN_PERSON);
        AssistantChatResponse skin = service.chat(PATIENT_ID,
                request(user("پوستم جوش زده و خارش داره، حضوری")));
        assertEquals(State.PROPOSAL, skin.state());
        verify(proposalService).propose(eq(PATIENT_ID), eq(dermatology),
                eq(ConsultationType.IN_PERSON), any(), any(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class));

        proposalSucceedsFor(orthopedics, ConsultationType.IN_PERSON);
        AssistantChatResponse joint = service.chat(PATIENT_ID,
                request(user("زانو و کمرم درد می‌کنه، حضوری")));
        assertEquals(State.PROPOSAL, joint.state());
        verify(proposalService).propose(eq(PATIENT_ID), eq(orthopedics),
                eq(ConsultationType.IN_PERSON), any(), any(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class));

        proposalSucceedsFor(gastroenterology, ConsultationType.IN_PERSON);
        AssistantChatResponse stomach = service.chat(PATIENT_ID,
                request(user("معده‌ام درد می‌کنه و تهوع دارم، حضوری")));
        assertEquals(State.PROPOSAL, stomach.state());
        verify(proposalService).propose(eq(PATIENT_ID), eq(gastroenterology),
                eq(ConsultationType.IN_PERSON), any(), any(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class));
    }

    @Test
    @DisplayName("fallback resolves canonical specialty names against Persian database names")
    void fallbackResolvesPersianSpecialtyNames() {
        when(specialtyRepository.findAllByOrderByNameAsc()).thenReturn(List.of(
                new Specialty("پزشکی عمومی"), new Specialty("قلب و عروق"),
                new Specialty("مغز و اعصاب"), new Specialty("پوست و مو")));
        Specialty persianNeurology = new Specialty("مغز و اعصاب");
        geminiFails();
        lenient().when(proposalService.propose(eq(PATIENT_ID), any(Specialty.class),
                        eq(ConsultationType.VIRTUAL), any(), any(), anyString(), anyString(),
                        any(), any(AssistantProposalService.Constraints.class)))
                .thenReturn(proposalResult());

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سرم درد می‌کند، آنلاین")));

        assertEquals(State.PROPOSAL, reply.state());
        ArgumentCaptor<Specialty> specialty = ArgumentCaptor.forClass(Specialty.class);
        verify(proposalService).propose(eq(PATIENT_ID), specialty.capture(),
                eq(ConsultationType.VIRTUAL), any(), any(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class));
        assertEquals("مغز و اعصاب", specialty.getValue().getName());
        assertNotNull(persianNeurology);
    }

    @Test
    @DisplayName("child symptoms prefer pediatrics over a single symptom tie")
    void fallbackPrefersPediatricsForChild() {
        geminiFails();
        Specialty pediatrics = new Specialty("Pediatrics");
        when(specialtyRepository.findAllByOrderByNameAsc()).thenReturn(List.of(
                neurology, dermatology, pediatrics));
        lenient().when(proposalService.propose(eq(PATIENT_ID), eq(pediatrics),
                        eq(ConsultationType.IN_PERSON), any(), any(), anyString(), anyString(),
                        any(), any(AssistantProposalService.Constraints.class)))
                .thenReturn(proposalResult());

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("بچه‌ام سردرد داره، حضوری")));

        assertEquals(State.PROPOSAL, reply.state());
        verify(proposalService).propose(eq(PATIENT_ID), eq(pediatrics),
                eq(ConsultationType.IN_PERSON), any(), any(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class));
    }

    @Test
    @DisplayName("ambiguous symptoms ask a clarifying question instead of picking a specialty")
    void fallbackAsksClarificationForAmbiguousSymptoms() {
        geminiFails();

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم و پوستم هم جوش زده")));

        assertEquals(State.ASK, reply.state());
        assertEquals(Mode.FALLBACK, reply.mode());
        assertTrue(reply.message().contains("مغز و اعصاب"));
        assertTrue(reply.message().contains("پوست و مو"));
        verify(proposalService, never()).propose(any(), any(), any(), any(), any(), any(), any(),
                any(), any());
    }

    @Test
    @DisplayName("vague symptoms ask for more information without guessing")
    void fallbackAsksForVagueSymptoms() {
        geminiFails();

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("حالم خوب نیست")));

        assertEquals(State.ASK, reply.state());
        assertEquals(Mode.FALLBACK, reply.mode());
        verify(proposalService, never()).propose(any(), any(), any(), any(), any(), any(), any(),
                any(), any());
    }

    @Test
    @DisplayName("fallback honors corrections to session type, day and specialty")
    void fallbackHonorsCorrections() {
        geminiFails();
        proposalSucceedsFor(gastroenterology, ConsultationType.VIRTUAL);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم، حضوری می‌خوام، فردا"),
                        assistant("ترجیح می‌دهید ویزیت حضوری باشد یا آنلاین؟"),
                        user("نه، اشتباه کردم، معده‌ام درد می‌کند، آنلاین و پس فردا")));

        assertEquals(State.PROPOSAL, reply.state(), reply.message());
        Instant expectedFrom = NOW.atZone(ZoneOffset.UTC).toLocalDate().plusDays(2)
                .atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant expectedTo = NOW.atZone(ZoneOffset.UTC).toLocalDate().plusDays(3)
                .atStartOfDay(ZoneOffset.UTC).toInstant();
        verify(proposalService).propose(eq(PATIENT_ID), eq(gastroenterology),
                eq(ConsultationType.VIRTUAL), eq(expectedFrom), eq(expectedTo),
                anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class));
    }

    @Test
    @DisplayName("fallback extracts doctor, location, date and time constraints for the appointment search")
    void fallbackPassesDoctorLocationAndTimeConstraints() {
        geminiFails();
        proposalSucceedsFor(neurology, ConsultationType.IN_PERSON);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم، با دکتر رضایی در تهران، پنجشنبه ساعت ۱۰ صبح، حضوری")));

        assertEquals(State.PROPOSAL, reply.state());
        ArgumentCaptor<AssistantProposalService.Constraints> constraints =
                ArgumentCaptor.forClass(AssistantProposalService.Constraints.class);
        ArgumentCaptor<Instant> from = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> to = ArgumentCaptor.forClass(Instant.class);
        verify(proposalService).propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.IN_PERSON), from.capture(), to.capture(), anyString(),
                anyString(), any(), constraints.capture());

        // 2026-12-16 is Wednesday; the next Thursday is 2026-12-17.
        assertEquals(Instant.parse("2026-12-17T00:00:00Z"), from.getValue());
        assertEquals(Instant.parse("2026-12-18T00:00:00Z"), to.getValue());
        assertEquals("رضایی", constraints.getValue().doctorName());
        assertEquals("تهران", constraints.getValue().locationHint());
        assertEquals(LocalTime.of(10, 0), constraints.getValue().timeFrom());
        assertEquals(LocalTime.of(11, 0), constraints.getValue().timeTo());
    }

    @Test
    @DisplayName("conflicting session preferences in one message ask again instead of guessing")
    void fallbackAsksOnConflictingSessionTypes() {
        geminiFails();

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم"), user("حضوری یا آنلاین فرقی نداره")));

        assertEquals(State.ASK, reply.state());
        assertTrue(reply.message().contains("حضوری"));
        verify(proposalService, never()).propose(any(), any(), any(), any(), any(), any(), any(),
                any(), any());
    }

    @Test
    @DisplayName("fallback reports no availability without fabricating a proposal")
    void fallbackNoAvailabilityDoesNotFabricateOptions() {
        geminiFails();
        when(proposalService.propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.VIRTUAL), any(), isNull(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class))).thenReturn(null);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم ویزیت آنلاین")));

        assertEquals(State.NO_AVAILABILITY, reply.state());
        assertEquals(Mode.FALLBACK, reply.mode());
        assertNull(reply.proposal());
        assertTrue(reply.options().isEmpty());
    }

    @Test
    @DisplayName("no availability with constraints explains that the requested conditions found nothing")
    void fallbackNoAvailabilityMentionsConstraints() {
        geminiFails();
        when(proposalService.propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.IN_PERSON), any(), any(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class))).thenReturn(null);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم، حضوری، فردا ساعت ۸ صبح")));

        assertEquals(State.NO_AVAILABILITY, reply.state());
        assertTrue(reply.message().contains("شرایط درخواستی"));
        assertTrue(reply.options().isEmpty());
    }

    @Test
    @DisplayName("emergency detection never depends on Gemini")
    void emergencyDoesNotCallGemini() {
        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("درد قفسه سینه دارم")));

        assertEquals(State.EMERGENCY, reply.state());
        verify(geminiClient, never()).chatJson(anyString(), any());
        verify(proposalService, never()).propose(any(), any(), any(), any(), any(), any(), any(),
                any(), any());
    }

    @Test
    @DisplayName("explicit Solar Hijri date selects the matching future day")
    void fallbackUnderstandsSolarHijriDate() {
        geminiFails();
        proposalSucceedsFor(neurology, ConsultationType.IN_PERSON);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم، حضوری، ۲۶ آذر ۱۴۰۵")));

        assertEquals(State.PROPOSAL, reply.state(), reply.message());
        ArgumentCaptor<Instant> from = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> to = ArgumentCaptor.forClass(Instant.class);
        verify(proposalService).propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.IN_PERSON), from.capture(), to.capture(), anyString(),
                anyString(), any(), any(AssistantProposalService.Constraints.class));
        // 26 Azar 1405 is 2026-12-17.
        assertEquals(Instant.parse("2026-12-17T00:00:00Z"), from.getValue());
        assertEquals(Instant.parse("2026-12-18T00:00:00Z"), to.getValue());
    }

    @Test
    @DisplayName("explicit Solar Hijri date range keeps both endpoints")
    void fallbackUnderstandsSolarHijriDateRange() {
        geminiFails();
        proposalSucceedsFor(neurology, ConsultationType.IN_PERSON);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم، حضوری، از ۲۵ تا ۲۷ آذر ۱۴۰۵")));

        assertEquals(State.PROPOSAL, reply.state(), reply.message());
        ArgumentCaptor<Instant> from = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> to = ArgumentCaptor.forClass(Instant.class);
        verify(proposalService).propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.IN_PERSON), from.capture(), to.capture(), anyString(),
                anyString(), any(), any(AssistantProposalService.Constraints.class));
        assertEquals(Instant.parse("2026-12-16T00:00:00Z"), from.getValue());
        assertEquals(Instant.parse("2026-12-19T00:00:00Z"), to.getValue());
    }

    @Test
    @DisplayName("a past date is rejected and never becomes a future appointment search")
    void fallbackRejectsPastDate() {
        geminiFails();

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم، حضوری، ۲۴ آذر ۱۴۰۵")));

        assertEquals(State.ASK, reply.state());
        assertEquals(Mode.FALLBACK, reply.mode());
        assertTrue(reply.message().contains("گذشته"));
        verify(proposalService, never()).propose(any(), any(), any(), any(), any(), any(), any(),
                any(), any());
    }

    @Test
    @DisplayName("answering a specialty clarification selects one of the offered specialties")
    void fallbackResolvesClarificationAnswer() {
        geminiFails();
        proposalSucceedsFor(dermatology, ConsultationType.IN_PERSON);

        AssistantChatResponse question = service.chat(PATIENT_ID,
                request(user("سردرد دارم و پوستم هم جوش زده")));
        assertEquals(State.ASK, question.state());
        assertTrue(question.message().contains("پوست و مو"));

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم و پوستم هم جوش زده"),
                        assistant(question.message()), user("پوست، حضوری")));

        assertEquals(State.PROPOSAL, reply.state(), reply.message());
        verify(proposalService).propose(eq(PATIENT_ID), eq(dermatology),
                eq(ConsultationType.IN_PERSON), any(), any(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class));
    }

    @Test
    @DisplayName("later corrections override doctor, location and time preferences")
    void fallbackLaterCorrectionsOverrideConstraints() {
        geminiFails();
        proposalSucceedsFor(neurology, ConsultationType.IN_PERSON);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم، حضوری، با دکتر رضایی در تهران، فردا ساعت ۱۰ صبح"),
                        assistant("گزینه‌ها را ببینید"),
                        user("نه، با دکتر احمدی در اصفهان، عصر")));

        assertEquals(State.PROPOSAL, reply.state(), reply.message());
        ArgumentCaptor<AssistantProposalService.Constraints> constraints =
                ArgumentCaptor.forClass(AssistantProposalService.Constraints.class);
        verify(proposalService).propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.IN_PERSON), any(), any(), anyString(), anyString(), any(),
                constraints.capture());
        assertEquals("احمدی", constraints.getValue().doctorName());
        assertEquals("اصفهان", constraints.getValue().locationHint());
        assertEquals(LocalTime.of(12, 0), constraints.getValue().timeFrom());
        assertEquals(LocalTime.of(18, 0), constraints.getValue().timeTo());
    }

    @Test
    @DisplayName("location extraction keeps the district and the city together")
    void fallbackKeepsDistrictAndCityInLocationHint() {
        geminiFails();
        proposalSucceedsFor(neurology, ConsultationType.IN_PERSON);

        service.chat(PATIENT_ID, request(user("سردرد دارم، حضوری، فردا، در منطقه ۳ تهران")));

        ArgumentCaptor<AssistantProposalService.Constraints> constraints =
                ArgumentCaptor.forClass(AssistantProposalService.Constraints.class);
        verify(proposalService).propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.IN_PERSON), any(), any(), anyString(), anyString(), any(),
                constraints.capture());
        assertEquals("منطقه ۳ تهران", constraints.getValue().locationHint());
    }

    @Test
    @DisplayName("no availability asks whether the patient wants to change a constraint")
    void noAvailabilityAsksToChangeConstraint() {
        geminiFails();
        when(proposalService.propose(eq(PATIENT_ID), eq(neurology),
                eq(ConsultationType.IN_PERSON), any(), any(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class))).thenReturn(null);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد دارم، حضوری، فردا ساعت ۸ صبح")));

        assertEquals(State.NO_AVAILABILITY, reply.state());
        assertTrue(reply.message().contains("آیا می‌خواهید"));
    }

    @Test
    @DisplayName("negated symptoms do not drive the fallback specialty choice")
    void fallbackIgnoresNegatedSymptoms() {
        geminiFails();
        proposalSucceedsFor(dermatology, ConsultationType.IN_PERSON);

        AssistantChatResponse reply = service.chat(PATIENT_ID,
                request(user("سردرد ندارم ولی پوستم جوش زده، حضوری")));

        assertEquals(State.PROPOSAL, reply.state(), reply.message());
        verify(proposalService).propose(eq(PATIENT_ID), eq(dermatology),
                eq(ConsultationType.IN_PERSON), any(), any(), anyString(), anyString(), any(),
                any(AssistantProposalService.Constraints.class));
    }
}
