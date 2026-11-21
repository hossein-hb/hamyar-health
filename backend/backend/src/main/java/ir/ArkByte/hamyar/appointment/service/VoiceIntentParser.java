package ir.ArkByte.hamyar.appointment.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;

/**
 * Turns the free-text of a voice/text booking request into a structured intent (API 3.6.1).
 *
 * <p>Deliberately deterministic: no model call is made, so the flow works with the stubbed speech
 * stack. It extracts a specialty keyword, the requested session type and a coarse day window; when
 * nothing matches, the proposal is created with just the transcript so the user can refine it via
 * API 3.6.3.</p>
 */
@Component
public class VoiceIntentParser {

    /** Specialty synonyms mapped to the names seeded in {@code specialties}. */
    private static final Map<String, String> SPECIALTY_WORDS = buildSpecialtyWords();

    private static Map<String, String> buildSpecialtyWords() {
        Map<String, String> words = new LinkedHashMap<>();
        words.put("قلب", "Cardiology");
        words.put("قلبی", "Cardiology");
        words.put("قلب و عروق", "Cardiology");
        words.put("cardio", "Cardiology");
        words.put("پوست", "Dermatology");
        words.put("skin", "Dermatology");
        words.put("ارتوپدی", "Orthopedics");
        words.put("زانو", "Orthopedics");
        words.put("کمر", "Orthopedics");
        words.put("ortho", "Orthopedics");
        words.put("مغز و اعصاب", "Neurology");
        words.put("سردرد", "Neurology");
        words.put("میگرن", "Neurology");
        words.put("neuro", "Neurology");
        words.put("اطفال", "Pediatrics");
        words.put("کودک", "Pediatrics");
        words.put("child", "Pediatrics");
        words.put("روان", "Psychiatry");
        words.put("افسردگی", "Psychiatry");
        words.put("اضطراب", "Psychiatry");
        words.put("psych", "Psychiatry");
        words.put("گوش", "Ear, Nose and Throat");
        words.put("حلق", "Ear, Nose and Throat");
        words.put("بینی", "Ear, Nose and Throat");
        words.put("ent", "Ear, Nose and Throat");
        words.put("گوارش", "Gastroenterology");
        words.put("معده", "Gastroenterology");
        words.put("شکم", "Gastroenterology");
        words.put("gastro", "Gastroenterology");
        words.put("داخلی", "Internal Medicine");
        words.put("internal", "Internal Medicine");
        words.put("عمومی", "General Practice");
        words.put("چکاپ", "General Practice");
        words.put("general", "General Practice");
        return Map.copyOf(words);
    }

    /**
     * Parse one request.
     *
     * @param now  the current instant, used to anchor relative day words
     * @param zone the application time zone
     */
    public Intent parse(String text, Instant now, ZoneId zone) {
        if (text == null || text.isBlank()) {
            return Intent.empty();
        }
        String normalized = text.toLowerCase(Locale.ROOT).replace('\u200c', ' ').trim();
        LocalDate today = LocalDate.ofInstant(now, zone);
        return new Intent(specialty(normalized), sessionType(normalized), from(normalized, today),
                to(normalized, today));
    }

    private String specialty(String normalized) {
        return SPECIALTY_WORDS.entrySet().stream()
                .filter(entry -> normalized.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
    }

    private ConsultationType sessionType(String normalized) {
        if (containsAny(normalized, "آنلاین", "انلاین", "ویدیو", "ویدئو", "مجازی", "online", "video")) {
            return ConsultationType.VIRTUAL;
        }
        if (containsAny(normalized, "حضوری", "مطب", "کلینیک", "in person", "in-person")) {
            return ConsultationType.IN_PERSON;
        }
        return null;
    }

    private LocalDate from(String normalized, LocalDate today) {
        if (normalized.contains("فردا")) {
            return today.plusDays(1);
        }
        if (normalized.contains("هفته بعد") || normalized.contains("هفته آینده")) {
            return today.plusWeeks(1);
        }
        return today;
    }

    private LocalDate to(String normalized, LocalDate today) {
        if (normalized.contains("فردا")) {
            return today.plusDays(1);
        }
        if (normalized.contains("هفته بعد") || normalized.contains("هفته آینده")) {
            return today.plusWeeks(2).minusDays(1);
        }
        if (normalized.contains("این هفته")) {
            return today.plusDays(7);
        }
        return today;
    }

    private static boolean containsAny(String text, String... words) {
        for (String word : words) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Structured intent of one request.
     *
     * @param specialtyName seeded specialty name, or null when no keyword matched
     * @param sessionType   requested delivery mode, or null when the user did not say
     * @param dayFrom       first day the user is willing to visit (today when unsaid)
     * @param dayTo         last day of the window (same as {@code dayFrom} when unsaid)
     */
    public record Intent(String specialtyName, ConsultationType sessionType, LocalDate dayFrom,
                         LocalDate dayTo) {

        /** Nothing could be extracted. */
        public static Intent empty() {
            return new Intent(null, null, null, null);
        }

        /** Ordered candidate window, tolerating a null lower bound. */
        public List<LocalDate> window() {
            return dayFrom == null || dayTo == null ? List.of() : List.of(dayFrom, dayTo);
        }
    }
}
