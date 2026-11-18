package ir.ArkByte.hamyar.assessment.service;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * Deterministic keyword classifier used as the assessment engine (ERD D33
 * {@code engine=RULE_BASED}, API 4.1.1).
 *
 * <p>It scores Persian and English symptom words against one entry per seeded specialty and picks
 * the best match; the emergency check runs independently of that choice, so a warning sign always
 * wins over a routine specialty suggestion (test AI-005).</p>
 *
 * <p><strong>TODO(clinical):</strong> the keyword and warning-sign lists below are an engineering
 * placeholder. The test plan (B1-16, AI section) requires the emergency phrase list and the
 * expected specialty of every case to be written or reviewed by a medical advisor before KPI 6 is
 * measured, so treat this table as configuration awaiting that sign-off.</p>
 */
@Component
public class RuleBasedSymptomAnalyzer implements SymptomAnalyzer {

    /** Specialty names exactly as seeded in {@code db/init/002_reference_data.sql}. */
    private static final String CARDIOLOGY = "Cardiology";
    private static final String NEUROLOGY = "Neurology";
    private static final String DERMATOLOGY = "Dermatology";
    private static final String ORTHOPEDICS = "Orthopedics";
    private static final String ENT = "Ear, Nose and Throat";
    private static final String GASTROENTEROLOGY = "Gastroenterology";
    private static final String PSYCHIATRY = "Psychiatry";
    private static final String PEDIATRICS = "Pediatrics";
    private static final String INTERNAL_MEDICINE = "Internal Medicine";
    private static final String GENERAL_PRACTICE = "General Practice";

    /** Warning signs that always raise the emergency flag; one hit is enough. */
    private static final List<String> EMERGENCY_SIGNS = List.of(
            "درد قفسه سینه", "درد در قفسه سینه", "فشار روی قفسه سینه", "سکته", "فلج ناگهانی",
            "تنگی نفس شدید", "خونریزی شدید", "بیهوش", "از حال", "تشنج", "خودکشی", "به خودم آسیب",
            "chest pain", "stroke", "severe bleeding", "unconscious", "seizure", "suicidal");

    /**
     * Symptom words per specialty, most specific specialty first so ties resolve towards the more
     * specialised referral.
     */
    private static final Map<String, List<String>> SPECIALTY_KEYWORDS = buildKeywords();

    private static Map<String, List<String>> buildKeywords() {
        Map<String, List<String>> keywords = new LinkedHashMap<>();
        keywords.put(CARDIOLOGY, List.of(
                "قلب", "قلبی", "تپش قلب", "فشار خون", "کلسترول", "چربی خون", "رگ قلب",
                "heart", "palpitation", "blood pressure", "chest tightness"));
        keywords.put(NEUROLOGY, List.of(
                "سردرد", "میگرن", "سرگیجه", "تشنج", "بی حسی", "لرزش", "فراموشی", "دوبینی",
                "headache", "migraine", "dizziness", "numbness", "memory loss"));
        keywords.put(DERMATOLOGY, List.of(
                "پوست", "جوش", "خارش", "کهیر", "قارچ", "ریزش مو", "لکه پوستی", "اگزما",
                "skin", "rash", "acne", "itch", "hair loss", "eczema"));
        keywords.put(ORTHOPEDICS, List.of(
                "زانو", "کمر", "کمردرد", "شانه", "مفصل", "استخوان", "شکستگی", "پیچ خوردگی",
                "knee", "back pain", "shoulder", "joint", "fracture", "sprain"));
        keywords.put(ENT, List.of(
                "گوش", "گلو", "بینی", "سینوس", "شنوایی", "لوزه", "گرفتگی صدا", "خروسک",
                "ear", "throat", "nose", "sinus", "hearing", "sore throat"));
        keywords.put(GASTROENTEROLOGY, List.of(
                "معده", "شکم", "تهوع", "استفراغ", "اسهال", "یبوست", "رفلاکس", "سوزش سر دل", "کبد",
                "stomach", "abdomen", "nausea", "vomiting", "diarrhea", "constipation", "reflux"));
        keywords.put(PSYCHIATRY, List.of(
                "اضطراب", "افسردگی", "استرس", "بی خوابی", "وحشت", "وسواس", "روحی", "خلق",
                "anxiety", "depression", "stress", "insomnia", "panic", "ocd"));
        keywords.put(PEDIATRICS, List.of(
                "کودک", "نوزاد", "شیرخوار", "اطفال", "بچه",
                "child", "infant", "baby", "toddler"));
        keywords.put(INTERNAL_MEDICINE, List.of(
                "دیابت", "قند خون", "تیروئید", "کم خونی", "تب", "خستگی", "عفونت", "سرماخوردگی",
                "diabetes", "thyroid", "anemia", "fever", "fatigue", "infection", "cold"));
        keywords.put(GENERAL_PRACTICE, List.of(
                "چکاپ", "معاینه عمومی", "مشاوره", "درد عمومی",
                "checkup", "general", "consultation"));
        return Map.copyOf(keywords);
    }

    @Override
    public Analysis analyze(String text) {
        if (text == null || text.isBlank()) {
            return Analysis.empty();
        }
        String normalized = normalize(text);
        boolean emergency = EMERGENCY_SIGNS.stream().anyMatch(normalized::contains);
        return new Analysis(bestSpecialty(normalized), emergency);
    }

    /**
     * Highest keyword score; on a tie the earlier entry wins, and when nothing matches the text is
     * left without a suggestion so the response can say "no specialty".
     */
    private String bestSpecialty(String normalized) {
        String best = null;
        int bestScore = 0;
        for (Map.Entry<String, List<String>> entry : SPECIALTY_KEYWORDS.entrySet()) {
            int score = (int) entry.getValue().stream().filter(normalized::contains).count();
            if (score > bestScore) {
                best = entry.getKey();
                bestScore = score;
            }
        }
        return best;
    }

    /**
     * Folds Persian orthography (Arabic yeh/kaf, ZWNJ, diacritics) and lowercases, so partially
     * written or differently encoded input still matches the keyword list.
     */
    private static String normalize(String text) {
        String folded = text
                .replace('ي', 'ی')
                .replace('ك', 'ک')
                .replace('\u200c', ' ')
                .replace('\u200f', ' ')
                .replace('\u200e', ' ');
        String withoutDiacritics = Normalizer.normalize(folded, Normalizer.Form.NFKC)
                .replaceAll("[\\u064B-\\u065F\\u0670]", "");
        return withoutDiacritics.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }
}
