package ir.ArkByte.hamyar.assistant.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.assessment.service.AssessmentMessages;
import ir.ArkByte.hamyar.assessment.service.SymptomAnalyzer;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatRequest;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse.AssistantOptionResponse;
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse.State;
import ir.ArkByte.hamyar.assistant.service.AssistantInterpreter.Interpretation;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;

/**
 * Text/voice booking assistant (B3-13). One call is one step: the LLM extracts the complaint and
 * the user's preferences, the assistant asks what is missing, and once it knows enough it offers
 * real doctors and slots from the database. It never books: the user confirms the draft proposal
 * through the existing confirm endpoint, and it is explicitly not a diagnostic tool.
 */
@Service
public class AssistantService {

    private static final Map<String, String> FA = Map.of(
            "General Practice", "پزشک عمومی", "Internal Medicine", "داخلی", "Cardiology", "قلب و عروق",
            "Neurology", "مغز و اعصاب", "Dermatology", "پوست و مو", "Orthopedics", "ارتوپدی",
            "Ear, Nose and Throat", "گوش و حلق و بینی", "Gastroenterology", "گوارش",
            "Psychiatry", "روان‌پزشکی", "Pediatrics", "کودکان");
    private static final String NOT_DIAGNOSIS =
            "این راهنمایی اولیه است و تشخیص قطعی یا جایگزین معاینه پزشک نیست.";
    private static final int MAX_WINDOW_DAYS = 60;

    private final AssistantInterpreter interpreter;
    private final AssistantProposalService proposalService;
    private final SpecialtyRepository specialtyRepository;
    private final SymptomAnalyzer symptomAnalyzer;
    private final Clock clock;

    public AssistantService(AssistantInterpreter interpreter, AssistantProposalService proposalService,
                            SpecialtyRepository specialtyRepository, SymptomAnalyzer symptomAnalyzer,
                            Clock clock) {
        this.interpreter = interpreter;
        this.proposalService = proposalService;
        this.specialtyRepository = specialtyRepository;
        this.symptomAnalyzer = symptomAnalyzer;
        this.clock = clock;
    }

    public AssistantChatResponse chat(Long userId, AssistantChatRequest request) {
        List<AssistantChatRequest.TurnRequest> history = request.history();
        if (!"user".equals(history.get(history.size() - 1).role())) {
            throw new BusinessRuleViolationException("آخرین پیام گفتگو باید از کاربر باشد");
        }
        String userText = history.stream().filter(turn -> "user".equals(turn.role()))
                .map(AssistantChatRequest.TurnRequest::content).collect(Collectors.joining(" . "));

        // Safety first and independent of the LLM: a warning sign stops the booking flow.
        if (symptomAnalyzer.analyze(userText).emergency()) {
            return new AssistantChatResponse(State.EMERGENCY, AssessmentMessages.EMERGENCY_MESSAGE,
                    AssessmentMessages.DISCLAIMER, null, List.of());
        }

        ZoneId zone = clock.getZone();
        LocalDate today = LocalDate.now(clock);
        List<Specialty> specialties = specialtyRepository.findAllByOrderByNameAsc();
        Interpretation facts = interpreter.interpret(history,
                specialties.stream().map(Specialty::getName).toList(), today, zone);

        if (facts.problem() == null) {
            return ask(facts.question() != null ? facts.question()
                    : "لطفاً مشکل یا علائم خود را بگویید تا بهترین پزشک را پیشنهاد کنم.");
        }
        Specialty specialty = resolveSpecialty(facts, userText, specialties);
        if (specialty == null) {
            return ask(facts.question() != null ? facts.question()
                    : "این مشکل بیشتر مربوط به کدام قسمت بدن است و از کی شروع شده؟");
        }
        ConsultationType type = facts.sessionType();
        if (type == null) {
            return ask("ترجیح می‌دهید ویزیت حضوری باشد یا آنلاین؟");
        }

        Instant now = clock.instant();
        LocalDate dayFrom = facts.dayFrom() == null || facts.dayFrom().isBefore(today) ? null : facts.dayFrom();
        LocalDate dayTo = facts.dayTo();
        if (dayTo != null && (dayTo.isBefore(dayFrom == null ? today : dayFrom)
                || dayTo.isAfter(today.plusDays(MAX_WINDOW_DAYS)))) {
            dayTo = null;
        }
        boolean windowed = dayFrom != null || dayTo != null;
        Instant from = dayFrom == null ? now : dayFrom.atStartOfDay(zone).toInstant();
        Instant to = dayTo == null ? null : dayTo.plusDays(1).atStartOfDay(zone).toInstant();

        String problem = truncate(facts.problem());
        AssistantProposalService.Result result = proposalService.propose(userId, specialty, type, from,
                to, problem, truncate(userText), zone);
        String specialtyFa = FA.getOrDefault(specialty.getName(), specialty.getName());
        if (result == null) {
            String message = windowed
                    ? "در بازه زمانی درخواستی، نوبت آزادی برای متخصص " + specialtyFa
                            + " پیدا نشد. می‌توانید زمان دیگری بگویید."
                    : "فعلاً نوبت آزادی برای متخصص " + specialtyFa + " به‌صورت "
                            + (type == ConsultationType.VIRTUAL ? "آنلاین" : "حضوری")
                            + " پیدا نشد. می‌توانید نوع ویزیت را تغییر دهید یا بعداً دوباره تلاش کنید.";
            return new AssistantChatResponse(State.NO_AVAILABILITY, message, NOT_DIAGNOSIS, null, List.of());
        }
        AssistantOptionResponse first = result.options().get(0);
        String message = "بر اساس توضیحات شما، مراجعه به متخصص " + specialtyFa + " مناسب به نظر می‌رسد. "
                + NOT_DIAGNOSIS + " نزدیک‌ترین نوبت، " + first.doctorName() + "، " + first.whenText()
                + " است. اگر مناسب است تأیید کنید، یا گزینه دیگری را انتخاب کنید.";
        return new AssistantChatResponse(State.PROPOSAL, message, NOT_DIAGNOSIS, result.proposal(),
                result.options());
    }

    private Specialty resolveSpecialty(Interpretation facts, String userText, List<Specialty> all) {
        if (facts.specialty() != null) {
            for (Specialty specialty : all) {
                if (specialty.getName().equalsIgnoreCase(facts.specialty())) {
                    return specialty;
                }
            }
        }
        String ruleBased = symptomAnalyzer.analyze(userText).specialtyName();
        if (ruleBased == null) {
            return null;
        }
        return specialtyRepository.findByNameIgnoreCase(ruleBased).orElse(null);
    }

    private static AssistantChatResponse ask(String question) {
        return new AssistantChatResponse(State.ASK, question, NOT_DIAGNOSIS, null, List.of());
    }

    private static String truncate(String text) {
        return text.length() <= 2000 ? text : text.substring(0, 2000);
    }
}
