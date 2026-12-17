package ir.ArkByte.hamyar.assessment.service;

import java.text.Normalizer;
import java.util.ArrayList;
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
 * wins over a routine specialty suggestion (test AI-005). When two specialties score equally, no
 * specialty is chosen and the tied candidates are returned so the caller can ask the user a
 * clarifying question instead of guessing.</p>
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
            "درد قفسه سینه", "درد در قفسه سینه", "فشار روی قفسه سینه", "درد شدید قفسه سینه",
            "درد سینه", "فشار سینه", "سکته", "سکته قلبی", "سکته مغزی", "فلج ناگهانی",
            "تنگی نفس شدید", "تنگی نفس", "خونریزی شدید", "خونریزی", "بیهوش", "از حال",
            "تشنج", "خودکشی", "به خودم آسیب", "مسمومیت",
            "chest pain", "stroke", "severe bleeding", "unconscious", "seizure", "suicidal",
            "shortness of breath");

    /** Words that negate a symptom when they directly follow it, or come right before it. */
    private static final List<String> NEGATION_AFTER = List.of(
            "ندارم", "نداری", "نداره", "ندارد", "نداریم", "ندارید", "ندارن",
            "نداشتم", "نداشتی", "نداشت", "نداشتیم", "نیست", "نیستم", "نیستی",
            "نیستیم", "نیستید", "نیستن", "نشده", "نشدم", "نشد", "نزده", "نکرده");
    private static final List<String> NEGATION_BEFORE = List.of("بدون", "بی", "نه");

    /**
     * Symptom words per specialty, most specific specialty first so ties resolve towards the more
     * specialised referral. Lists include common spoken forms and Persian orthographic variants.
     */
    private static final Map<String, List<String>> SPECIALTY_KEYWORDS = buildKeywords();

    private static Map<String, List<String>> buildKeywords() {
        Map<String, List<String>> keywords = new LinkedHashMap<>();
        keywords.put(CARDIOLOGY, List.of(
                "قلب", "قلبی", "قلب و عروق", "تپش قلب", "تپش", "طپش", "فشار خون", "فشارخون",
                "کلسترول", "چربی خون", "رگ قلب", "درد سینه", "قفسه سینه", "تنگی نفس",
                "تند می زنه", "تند میزنه", "نفسم بالا نمیاد",
                "نارسایی قلبی", "heart", "cardiac", "palpitation", "blood pressure",
                "chest tightness", "chest pain"));
        keywords.put(NEUROLOGY, List.of(
                "سردرد", "سر درد", "سرم درد", "سرم درد می‌کند", "کله درد", "میگرن", "سرگیجه",
                "سر گیجه", "تشنج", "صرع", "بی حسی", "بیحسی", "گزگز", "مورمور", "لرزش",
                "فراموشی", "دوبینی", "دو بینی", "ام اس", "اعصاب", "مغز و اعصاب", "مغز",
                "headache", "migraine", "dizziness", "numbness", "memory loss", "seizure",
                "neurology"));
        keywords.put(DERMATOLOGY, List.of(
                "پوست", "پوست و مو", "جوش", "خارش", "میخاره", "می خاره", "کهیر", "قارچ",
                "ریزش مو", "لکه پوستی", "لک", "اگزما", "تاول", "حساسیت پوستی", "درماتیت",
                "آکنه", "skin", "rash", "acne", "itch", "hair loss", "eczema", "dermatitis"));
        keywords.put(ORTHOPEDICS, List.of(
                "زانو", "کمر", "کمردرد", "کمر درد", "شانه", "مفصل", "مفاصل",
                "استخوان", "شکستگی", "پیچ خوردگی", "پیچخوردگی", "گردن درد", "گردن",
                "درد پا", "پا درد", "آرنج", "مچ", "رباط", "دیسک", "سیاتیک", "ارتوپدی",
                "knee", "back pain", "shoulder", "joint", "fracture", "sprain",
                "ortho", "orthopedic"));
        keywords.put(ENT, List.of(
                "گوش", "گلو", "گلودرد", "گلو درد", "بینی", "سینوس", "شنوایی",
                "لوزه", "گرفتگی صدا", "خروسک", "زکام", "آبریزش بینی", "عفونت گوش",
                "وزوز گوش", "گوش و حلق و بینی", "گوش، حلق و بینی", "ear", "throat",
                "nose", "sinus", "hearing", "sore throat", "tonsil"));
        keywords.put(GASTROENTEROLOGY, List.of(
                "معده", "معده درد", "شکم", "شکم درد", "دل درد", "دلم درد", "دل پیچه", "دلپیچه", "دلم پیچه",
                "دل به هم میخوره", "دل به هم می خوره", "دلم به هم میخوره",
                "دلم به هم می خوره", "تهوع", "استفراغ", "حالت تهوع",
                "اسهال", "یبوست", "رفلاکس", "سوزش سر دل", "سوزش معده", "کبد", "کبد چرب",
                "گوارش", "زخم معده", "نفخ", "stomach", "abdomen", "abdominal", "nausea",
                "vomiting", "diarrhea", "constipation", "reflux"));
        keywords.put(PSYCHIATRY, List.of(
                "اضطراب", "افسردگی", "استرس", "بی خوابی", "بیخوابی", "وحشت",
                "وسواس", "روحی", "خلق", "روان", "روانپزشکی", "روان پزشکی",
                "حمله عصبی", "پنیک", "anxiety", "depression", "stress", "insomnia",
                "panic", "ocd", "psych"));
        keywords.put(PEDIATRICS, List.of(
                "کودک", "نوزاد", "شیرخوار", "اطفال", "بچه", "بچم", "کودکان",
                "child", "infant", "baby", "toddler", "pediatric"));
        keywords.put(INTERNAL_MEDICINE, List.of(
                "دیابت", "قند خون", "قندخون", "تیروئید", "کم خونی", "کمخونی",
                "تب", "خستگی", "عفونت", "سرماخوردگی", "آنفولانزا", "آنفلوآنزا", "سرفه",
                "بیماری داخلی", "داخلی", "diabetes", "thyroid", "anemia", "fever",
                "fatigue", "infection", "cold", "internal"));
        keywords.put(GENERAL_PRACTICE, List.of(
                "چکاپ", "معاینه عمومی", "پزشک عمومی", "پزشکی عمومی", "دکتر عمومی",
                "مشاوره", "درد عمومی", "general practice", "checkup", "general",
                "consultation"));
        return Map.copyOf(keywords);
    }

    @Override
    public Analysis analyze(String text) {
        if (text == null || text.isBlank()) {
            return Analysis.empty();
        }
        String normalized = normalize(text);
        boolean emergency = EMERGENCY_SIGNS.stream().anyMatch(normalized::contains);

        List<String> matchedSymptoms = new ArrayList<>();
        List<String> matchedSpecialties = new ArrayList<>();

        for (Map.Entry<String, List<String>> entry : SPECIALTY_KEYWORDS.entrySet()) {
            List<String> hits = new ArrayList<>();
            for (String keyword : entry.getValue()) {
                if (hasAffirmedOccurrence(normalized, keyword) && !hits.contains(keyword)) {
                    hits.add(keyword);
                }
            }
            if (!hits.isEmpty()) {
                matchedSpecialties.add(entry.getKey());
            }
            for (String hit : hits) {
                if (!matchedSymptoms.contains(hit)) {
                    matchedSymptoms.add(hit);
                }
            }
        }

        // A child patient belongs to pediatrics even when a symptom also matches another field.
        if (matchedSpecialties.contains(PEDIATRICS)) {
            return new Analysis(PEDIATRICS, emergency, List.copyOf(matchedSymptoms),
                    List.of(PEDIATRICS));
        }
        // Symptoms matching different body systems are ambiguous: ask instead of guessing.
        if (matchedSpecialties.size() == 1) {
            return new Analysis(matchedSpecialties.get(0), emergency,
                    List.copyOf(matchedSymptoms), List.copyOf(matchedSpecialties));
        }
        return new Analysis(null, emergency, List.copyOf(matchedSymptoms),
                List.copyOf(matchedSpecialties));
    }

    /**
     * Matches an affirmed occurrence at a word start, so short words like «تب» do not match inside
     * unrelated words such as «اشتباه» and a negated phrase like «سردرد ندارم» is ignored.
     */
    private static boolean hasAffirmedOccurrence(String text, String keyword) {
        int from = 0;
        while (true) {
            int index = text.indexOf(keyword, from);
            if (index < 0) {
                return false;
            }
            if ((index == 0 || !isWordLetter(text.charAt(index - 1)))
                    && !isNegated(text, index, keyword.length())) {
                return true;
            }
            from = index + 1;
        }
    }

    private static boolean isNegated(String text, int start, int length) {
        String before = windowBefore(text, start);
        String[] beforeTokens = before.isBlank() ? new String[0] : before.split("\\s+");
        for (int i = Math.max(0, beforeTokens.length - 2); i < beforeTokens.length; i++) {
            if (NEGATION_BEFORE.contains(stripPunctuation(beforeTokens[i]))) {
                return true;
            }
        }
        String after = windowAfter(text, start + length);
        String[] afterTokens = after.isBlank() ? new String[0] : after.split("\\s+");
        int limit = Math.min(afterTokens.length, 4);
        for (int i = 0; i < limit; i++) {
            String token = stripPunctuation(afterTokens[i]);
            if (token.equals("و") || token.equals("ولی") || token.equals("اما")
                    || token.equals("امّا") || token.equals("لیکن")) {
                break;
            }
            if (NEGATION_AFTER.contains(token)) {
                return true;
            }
            if (token.equals("نمی") && i + 1 < afterTokens.length) {
                String next = stripPunctuation(afterTokens[i + 1]);
                if (next.startsWith("کن") || next.startsWith("گیر") || next.startsWith("شو") ||
                        next.equals("شه")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String windowBefore(String text, int start) {
        int from = Math.max(0, start - 32);
        int boundary = Math.max(lastSeparator(text, from, start), lastContrast(text, from, start));
        return text.substring(Math.max(from, boundary), start);
    }

    private static String windowAfter(String text, int end) {
        int to = Math.min(text.length(), end + 40);
        int boundary = firstBoundary(text, end, to);
        return text.substring(end, boundary);
    }

    private static int lastSeparator(String text, int from, int to) {
        for (int i = to - 1; i >= from; i--) {
            if (isSeparator(text.charAt(i))) {
                return i + 1;
            }
        }
        return from;
    }

    private static int lastContrast(String text, int from, int to) {
        int best = from;
        String slice = text.substring(from, to);
        for (String word : List.of("ولی", "اما", "امّا", "لیکن", "فقط")) {
            int index = slice.lastIndexOf(word);
            if (index >= 0) {
                best = Math.max(best, from + index + word.length());
            }
        }
        return best;
    }

    private static int firstBoundary(String text, int from, int to) {
        for (int i = from; i < to; i++) {
            if (isSeparator(text.charAt(i))) {
                return i;
            }
        }
        String slice = text.substring(from, to);
        int best = to;
        for (String word : List.of("ولی", "اما", "امّا", "لیکن", "فقط")) {
            int index = slice.indexOf(word);
            if (index >= 0) {
                best = Math.min(best, from + index);
            }
        }
        return best;
    }

    private static boolean isSeparator(char c) {
        return c == '.' || c == ',' || c == ';' || c == ':' || c == '!' || c == '?'
                || c == '،' || c == '؛' || c == '\n';
    }

    private static String stripPunctuation(String token) {
        int start = 0;
        int end = token.length();
        while (start < end && isSeparator(token.charAt(start))) {
            start++;
        }
        while (end > start && isSeparator(token.charAt(end - 1))) {
            end--;
        }
        return token.substring(start, end);
    }

    private static boolean isWordLetter(char c) {
        return (c >= 'آ' && c <= 'ی') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
    }

    /**
     * Folds Persian orthography (Arabic yeh/kaf, ZWNJ, diacritics, tatweel) and lowercases, so
     * partially written or differently encoded input still matches the keyword list.
     */
    static String normalize(String text) {
        String folded = text
                .replace('ي', 'ی')
                .replace('ى', 'ی')
                .replace('ك', 'ک')
                .replace('ة', 'ه')
                .replace('\u200c', ' ')
                .replace('\u200d', ' ')
                .replace('\u200f', ' ')
                .replace('\u200e', ' ');
        String withoutDiacritics = Normalizer.normalize(folded, Normalizer.Form.NFKC)
                .replaceAll("[\\u064B-\\u065F\\u0670\\u0640]", "");
        return withoutDiacritics.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }
}
