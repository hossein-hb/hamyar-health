package ir.ArkByte.hamyar.assessment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Deterministic symptom extraction behind the assessment and fallback assistant flows. */
class RuleBasedSymptomAnalyzerTest {

    private final RuleBasedSymptomAnalyzer analyzer = new RuleBasedSymptomAnalyzer();

    @Test
    @DisplayName("headache and neurological expressions map to neurology")
    void headacheMapsToNeurology() {
        SymptomAnalyzer.Analysis result = analyzer.analyze("از دیشب سرم درد می‌کند و سرگیجه دارم");

        assertEquals("Neurology", result.specialtyName());
        assertTrue(result.matchedSymptoms().contains("سرم درد"));
        assertTrue(result.matchedSymptoms().contains("سرگیجه"));
        assertFalse(result.emergency());
    }

    @Test
    @DisplayName("palpitations and blood pressure map to cardiology")
    void heartSymptomsMapToCardiology() {
        SymptomAnalyzer.Analysis result = analyzer.analyze("قلبم تپش داره و فشار خونم بالاست");

        assertEquals("Cardiology", result.specialtyName());
        assertTrue(result.matchedSymptoms().contains("قلب"));
        assertTrue(result.matchedSymptoms().contains("فشار خون"));
    }

    @Test
    @DisplayName("skin symptoms map to dermatology with Persian spelling variants")
    void skinSymptomsMapToDermatology() {
        SymptomAnalyzer.Analysis result = analyzer.analyze("پوستم جوش زده و خارش داره");

        assertEquals("Dermatology", result.specialtyName());
        assertTrue(result.matchedSymptoms().contains("پوست"));
        assertTrue(result.matchedSymptoms().contains("جوش"));
        assertTrue(result.matchedSymptoms().contains("خارش"));
    }

    @Test
    @DisplayName("joint and back pain map to orthopedics")
    void jointSymptomsMapToOrthopedics() {
        SymptomAnalyzer.Analysis result = analyzer.analyze("زانو و کمرم درد می‌کنه");

        assertEquals("Orthopedics", result.specialtyName());
        assertTrue(result.matchedSymptoms().contains("زانو"));
        assertTrue(result.matchedSymptoms().contains("کمر"));
    }

    @Test
    @DisplayName("stomach symptoms map to gastroenterology")
    void stomachSymptomsMapToGastroenterology() {
        SymptomAnalyzer.Analysis result = analyzer.analyze("معده‌ام درد می‌کنه و حالت تهوع دارم");

        assertEquals("Gastroenterology", result.specialtyName());
        assertTrue(result.matchedSymptoms().contains("معده"));
        assertTrue(result.matchedSymptoms().contains("تهوع"));
    }

    @Test
    @DisplayName("multiple symptoms for different specialties return ambiguity instead of a guess")
    void multipleSpecialtiesAreAmbiguous() {
        SymptomAnalyzer.Analysis result = analyzer.analyze("سردرد دارم و پوستم هم جوش زده");

        assertNull(result.specialtyName());
        assertTrue(result.ambiguous());
        assertTrue(result.candidateSpecialties().contains("Neurology"));
        assertTrue(result.candidateSpecialties().contains("Dermatology"));
        assertTrue(result.matchedSymptoms().contains("سردرد"));
        assertTrue(result.matchedSymptoms().contains("جوش"));
    }

    @Test
    @DisplayName("child context outweighs a single symptom specialty")
    void childContextMapsToPediatrics() {
        SymptomAnalyzer.Analysis result = analyzer.analyze("بچه‌ام سردرد داره");

        assertEquals("Pediatrics", result.specialtyName());
        assertTrue(result.matchedSymptoms().contains("بچه"));
        assertTrue(result.matchedSymptoms().contains("سردرد"));
    }

    @Test
    @DisplayName("vague text returns no specialty and no candidates")
    void vagueTextHasNoSpecialty() {
        SymptomAnalyzer.Analysis result = analyzer.analyze("حالم خوب نیست");

        assertNull(result.specialtyName());
        assertTrue(result.matchedSymptoms().isEmpty());
        assertTrue(result.candidateSpecialties().isEmpty());
        assertFalse(result.ambiguous());
    }

    @Test
    @DisplayName("emergency signs win independently of specialty matching")
    void emergencySignsAreDetected() {
        SymptomAnalyzer.Analysis result = analyzer.analyze("درد قفسه سینه دارم");

        assertTrue(result.emergency());
        assertEquals("Cardiology", result.specialtyName());

        assertTrue(analyzer.analyze("خونریزی شدید دارم").emergency());
        assertTrue(analyzer.analyze("severe bleeding").emergency());
    }

    @Test
    @DisplayName("Arabic orthography and ZWNJ variants normalize to the same specialty")
    void spellingVariantsAreNormalized() {
        SymptomAnalyzer.Analysis arabic = analyzer.analyze("سرگيجه دارم");
        SymptomAnalyzer.Analysis zwnj = analyzer.analyze("بي حسي در دست دارم");

        assertEquals("Neurology", arabic.specialtyName());
        assertEquals("Neurology", zwnj.specialtyName());
        assertEquals("Dermatology", analyzer.analyze("پوستم ميخاره").specialtyName());
    }

    @Test
    @DisplayName("colloquial symptom phrases map to their specialty")
    void colloquialPhrasesMapToSpecialty() {
        assertEquals("Cardiology", analyzer.analyze("قلبم تند میزنه").specialtyName());
        assertEquals("Gastroenterology", analyzer.analyze("دلم به هم میخوره").specialtyName());
        assertEquals("Neurology", analyzer.analyze("کله دردم داره").specialtyName());
        assertEquals("Dermatology", analyzer.analyze("پوستم می‌خاره").specialtyName());
    }

    @Test
    @DisplayName("negated symptoms do not select a specialty")
    void negatedSymptomsAreIgnored() {
        SymptomAnalyzer.Analysis result = analyzer.analyze(
                "سردرد ندارم ولی پوستم جوش زده و میخاره");

        assertEquals("Dermatology", result.specialtyName());
        assertFalse(result.matchedSymptoms().contains("سردرد"));
        assertTrue(result.matchedSymptoms().contains("جوش"));

        SymptomAnalyzer.Analysis colloquialNegation = analyzer.analyze(
                "سرم درد نمی‌کنه، فقط معده‌ام درد می‌کنه");
        assertEquals("Gastroenterology", colloquialNegation.specialtyName());
        assertFalse(colloquialNegation.matchedSymptoms().contains("سرم درد"));

        SymptomAnalyzer.Analysis without = analyzer.analyze("بدون سردرد، فقط تب دارم");
        assertEquals("Internal Medicine", without.specialtyName());
        assertFalse(without.matchedSymptoms().contains("سردرد"));
    }

    @Test
    @DisplayName("emergency signs keep priority even when other symptoms are present")
    void emergencyPriorityWithMultipleSymptoms() {
        SymptomAnalyzer.Analysis result = analyzer.analyze(
                "سردرد دارم و درد قفسه سینه هم دارم");

        assertTrue(result.emergency());
        assertTrue(result.matchedSymptoms().contains("سردرد"));
    }
}
