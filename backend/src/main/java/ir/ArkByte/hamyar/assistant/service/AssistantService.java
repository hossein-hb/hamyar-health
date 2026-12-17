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
import ir.ArkByte.hamyar.assistant.api.dto.AssistantChatResponse.Mode;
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
 *
 * <p>When Gemini fails for any reason, the same turn continues with the deterministic
 * {@link AssistantInterpreter#interpretFallback} extraction and the response carries
 * {@link Mode#FALLBACK}. The appointment lookup and proposal flow are unchanged.</p>
 */
@Service
public class AssistantService {

    private static final Map<String, String> FA = Map.of(
            "General Practice", "پزشک عمومی", "Internal Medicine", "داخلی", "Cardiology", "قلب و عروق",
            "Neurology", "مغز و اعصاب", "Dermatology", "پوست و مو", "Orthopedics", "ارتوپدی",
            "Ear, Nose and Throat", "گوش و حلق و بینی", "Gastroenterology", "گوارش",
            "Psychiatry", "روان‌پزشکی", "Pediatrics", "کودکان");

    /**
     * Canonical seeded names plus the Persian display names used after migration V16, so the same
     * specialty resolves whether the database stores English or Persian names.
     */
    private static final Map<String, List<String>> SPECIALTY_ALIASES = Map.ofEntries(
            Map.entry("General Practice", List.of("General Practice", "پزشکی عمومی",
                    "پزشک عمومی", "دکتر عمومی", "عمومی")),
            Map.entry("Internal Medicine", List.of("Internal Medicine", "بیماری‌های داخلی",
                    "بیماری های داخلی", "داخلی")),
            Map.entry("Cardiology", List.of("Cardiology", "قلب و عروق", "قلب")),
            Map.entry("Neurology", List.of("Neurology", "مغز و اعصاب")),
            Map.entry("Dermatology", List.of("Dermatology", "پوست و مو", "پوست")),
            Map.entry("Orthopedics", List.of("Orthopedics", "ارتوپدی")),
            Map.entry("Ear, Nose and Throat", List.of("Ear, Nose and Throat",
                    "گوش، حلق و بینی", "گوش و حلق و بینی", "گوش و حلق")),
            Map.entry("Gastroenterology", List.of("Gastroenterology", "گوارش")),
            Map.entry("Psychiatry", List.of("Psychiatry", "روان‌پزشکی", "روان پزشکی",
                    "روانپزشکی")),
            Map.entry("Pediatrics", List.of("Pediatrics", "کودکان", "اطفال")));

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
        SymptomAnalyzer.Analysis safetyAnalysis = symptomAnalyzer.analyze(userText);
        if (safetyAnalysis.emergency()) {
            return new AssistantChatResponse(State.EMERGENCY, AssessmentMessages.EMERGENCY_MESSAGE,
                    AssessmentMessages.DISCLAIMER, null, List.of(), Mode.AI);
        }

        ZoneId zone = clock.getZone();
        LocalDate today = LocalDate.now(clock);
        List<Specialty> specialties = specialtyRepository.findAllByOrderByNameAsc();
        Interpretation facts;
        boolean fallback = false;
        try {
            facts = interpreter.interpret(history,
                    specialties.stream().map(Specialty::getName).toList(), today, zone);
        } catch (RuntimeException e) {
            // Gemini can fail for any reason (503, timeout, network, rate limit, bad response).
            // The deterministic flow keeps the conversation moving with the same facts extraction.
            facts = interpreter.interpretFallback(history, today, zone);
            fallback = true;
        }
        Mode mode = fallback ? Mode.FALLBACK : Mode.AI;

        if (facts.dateError() != null) {
            return ask(facts.dateError(), mode);
        }

        if (facts.problem() == null) {
            return ask(facts.question() != null ? facts.question()
                    : "لطفاً مشکل یا علائم خود را بگویید تا بهترین پزشک را پیشنهاد کنم.", mode);
        }
        Specialty specialty = resolveSpecialty(facts, safetyAnalysis, specialties);
        if (specialty == null) {
            String question = facts.question();
            if (question == null) {
                question = safetyAnalysis.candidateSpecialties().size() > 1
                        ? clarificationQuestion(safetyAnalysis)
                        : "لطفاً مشکل یا علائم خود را بیشتر توضیح دهید تا تخصص مناسب را پیدا کنم.";
            }
            return ask(question, mode);
        }
        ConsultationType type = facts.sessionType();
        if (type == null) {
            return ask("ترجیح می‌دهید ویزیت حضوری باشد یا آنلاین؟", mode);
        }

        Instant now = clock.instant();
        LocalDate dayFrom = facts.dayFrom();
        LocalDate dayTo = facts.dayTo();
        if (dayFrom != null && dayTo != null && dayTo.isBefore(dayFrom)) {
            return ask("بازه تاریخ درخواستی معتبر نیست. لطفاً تاریخ شروع و پایان را درست بگویید.",
                    mode);
        }
        if (dayTo != null && dayTo.isBefore(today)) {
            return ask("تاریخ درخواستی در گذشته است. لطفاً تاریخ امروز یا بعد از آن را انتخاب کنید.",
                    mode);
        }
        if (dayFrom != null && dayFrom.isBefore(today)) {
            dayFrom = today;
        }
        LocalDate maxDay = today.plusDays(MAX_WINDOW_DAYS);
        if ((dayFrom != null && dayFrom.isAfter(maxDay))
                || (dayTo != null && dayTo.isAfter(maxDay))) {
            return ask("تاریخ درخواستی بیش از " + MAX_WINDOW_DAYS
                    + " روز آینده است. لطفاً تاریخ نزدیک‌تری انتخاب کنید.", mode);
        }
        boolean windowed = dayFrom != null || dayTo != null;
        Instant from = dayFrom == null ? now : dayFrom.atStartOfDay(zone).toInstant();
        Instant to = dayTo == null ? null : dayTo.plusDays(1).atStartOfDay(zone).toInstant();

        String problem = truncate(facts.problem());
        AssistantProposalService.Constraints constraints = new AssistantProposalService.Constraints(
                facts.doctorName(), facts.locationHint(), facts.timeFrom(), facts.timeTo());
        AssistantProposalService.Result result = proposalService.propose(userId, specialty, type, from,
                to, problem, truncate(userText), zone, constraints);
        String specialtyFa = displayName(specialty);
        if (result == null) {
            boolean constrained = windowed || facts.doctorName() != null
                    || facts.locationHint() != null || facts.timeFrom() != null;
            String message = constrained
                    ? "با شرایط درخواستی شما، نوبت آزادی برای متخصص " + specialtyFa
                            + " پیدا نشد. آیا می‌خواهید یکی از شرایط (زمان، مکان، پزشک یا نوع ویزیت) را تغییر دهید؟"
                    : "فعلاً نوبت آزادی برای متخصص " + specialtyFa + " به‌صورت "
                            + (type == ConsultationType.VIRTUAL ? "آنلاین" : "حضوری")
                            + " پیدا نشد. آیا می‌خواهید نوع ویزیت را تغییر دهید یا بعداً دوباره تلاش کنید؟";
            return new AssistantChatResponse(State.NO_AVAILABILITY, message, NOT_DIAGNOSIS, null,
                    List.of(), mode);
        }
        AssistantOptionResponse first = result.options().get(0);
        String message = "بر اساس توضیحات شما، مراجعه به متخصص " + specialtyFa + " مناسب به نظر می‌رسد. "
                + NOT_DIAGNOSIS + " نزدیک‌ترین نوبت، " + first.doctorName() + "، " + first.whenText()
                + " است. اگر مناسب است تأیید کنید، یا گزینه دیگری را انتخاب کنید.";
        return new AssistantChatResponse(State.PROPOSAL, message, NOT_DIAGNOSIS, result.proposal(),
                result.options(), mode);
    }

    private Specialty resolveSpecialty(Interpretation facts, SymptomAnalyzer.Analysis analysis,
                                       List<Specialty> all) {
        if (facts.specialty() != null) {
            Specialty matched = matchSpecialty(facts.specialty(), all);
            if (matched != null) {
                return matched;
            }
        }
        String ruleBased = analysis.specialtyName();
        if (ruleBased == null) {
            return null;
        }
        Specialty matched = matchSpecialty(ruleBased, all);
        if (matched != null) {
            return matched;
        }
        return specialtyRepository.findByNameIgnoreCase(ruleBased).orElse(null);
    }

    private static Specialty matchSpecialty(String requested, List<Specialty> all) {
        String canonical = canonicalName(requested);
        for (Specialty specialty : all) {
            String storedKey = key(specialty.getName());
            for (String alias : SPECIALTY_ALIASES.getOrDefault(canonical,
                    List.of(canonical, requested))) {
                if (storedKey.equals(key(alias))) {
                    return specialty;
                }
            }
            if (storedKey.equals(key(requested))) {
                return specialty;
            }
        }
        return null;
    }

    private static String canonicalName(String name) {
        String candidateKey = key(name);
        for (Map.Entry<String, List<String>> entry : SPECIALTY_ALIASES.entrySet()) {
            if (key(entry.getKey()).equals(candidateKey)) {
                return entry.getKey();
            }
            for (String alias : entry.getValue()) {
                if (key(alias).equals(candidateKey)) {
                    return entry.getKey();
                }
            }
        }
        return name;
    }

    private static String displayName(Specialty specialty) {
        String canonical = canonicalName(specialty.getName());
        return FA.getOrDefault(canonical, specialty.getName());
    }

    private static String clarificationQuestion(SymptomAnalyzer.Analysis analysis) {
        List<String> names = analysis.candidateSpecialties().stream()
                .map(name -> FA.getOrDefault(canonicalName(name), name))
                .toList();
        return "علائم شما می‌تواند به چند تخصص مربوط باشد: " + String.join("، ", names)
                + ". کدام مورد را بیشتر مد نظر دارید؟";
    }

    private static String key(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('ي', 'ی')
                .replace('ك', 'ک')
                .replace('\u200c', ' ')
                .replace('،', ' ')
                .replace(',', ' ')
                .replace('-', ' ')
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(java.util.Locale.ROOT);
    }

    private static AssistantChatResponse ask(String question, Mode mode) {
        return new AssistantChatResponse(State.ASK, question, NOT_DIAGNOSIS, null, List.of(), mode);
    }

    private static String truncate(String text) {
        return text.length() <= 2000 ? text : text.substring(0, 2000);
    }
}
