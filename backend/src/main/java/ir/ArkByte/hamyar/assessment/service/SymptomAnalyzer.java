package ir.ArkByte.hamyar.assessment.service;

import java.util.List;

/**
 * Port of the symptom-analysis engine behind {@code POST /assessments} (API 4.1.1, FR-05).
 *
 * <p>The MVP ships the deterministic {@link RuleBasedSymptomAnalyzer}; a later LLM engine can be
 * plugged in by providing another implementation. The emergency flag is deliberately part of every
 * implementation so the safety warning can never depend on an unavailable model (test AI-005).</p>
 */
public interface SymptomAnalyzer {

    /** Analyse free-text symptoms. */
    Analysis analyze(String text);

    /**
     * Result of one analysis.
     *
     * @param specialtyName        name of the suggested specialty, or null when nothing matched or
     *                             when several specialties matched equally
     * @param emergency            whether the text contains warning signs that need emergency care
     * @param matchedSymptoms      symptom words found in the text, for tracing and tests
     * @param candidateSpecialties all specialties tied for the best score; more than one means the
     *                             text is ambiguous and the caller should ask a clarifying question
     */
    record Analysis(String specialtyName, boolean emergency, List<String> matchedSymptoms,
                    List<String> candidateSpecialties) {

        /** Backwards-compatible result without tracing information. */
        public Analysis(String specialtyName, boolean emergency) {
            this(specialtyName, emergency, List.of(),
                    specialtyName == null ? List.of() : List.of(specialtyName));
        }

        /** No suggestion and no warning sign. */
        public static Analysis empty() {
            return new Analysis(null, false, List.of(), List.of());
        }

        /** Whether the text matched more than one specialty with the same score. */
        public boolean ambiguous() {
            return specialtyName == null && candidateSpecialties.size() > 1;
        }
    }
}
