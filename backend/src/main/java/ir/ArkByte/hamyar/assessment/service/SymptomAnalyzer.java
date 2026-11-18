package ir.ArkByte.hamyar.assessment.service;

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
     * @param specialtyName name of the suggested specialty, or null when nothing matched; the
     *                      service resolves it against the {@code specialties} table
     * @param emergency     whether the text contains warning signs that need emergency care
     */
    record Analysis(String specialtyName, boolean emergency) {

        /** No suggestion and no warning sign. */
        public static Analysis empty() {
            return new Analysis(null, false);
        }
    }
}
