package ir.ArkByte.hamyar.doctor.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;

/**
 * Resolves the specialty names produced by the symptom analyzer and the booking assistant to the
 * persisted {@link Specialty} rows.
 *
 * <p>Migration V16 renamed the seeded rows to Persian display names while the analyzer keeps its
 * stable English canonical names. This resolver accepts both forms (plus common spoken variants),
 * so every flow resolves the same row without duplicating aliases.</p>
 */
@Component
public class SpecialtyResolver {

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

    private final SpecialtyRepository specialtyRepository;

    public SpecialtyResolver(SpecialtyRepository specialtyRepository) {
        this.specialtyRepository = specialtyRepository;
    }

    /** Finds the specialty row for a canonical English name or a Persian display name. */
    public Optional<Specialty> resolve(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(match(name, specialtyRepository.findAllByOrderByNameAsc()));
    }

    /** Matches against an already loaded specialty list; null when nothing matches. */
    public Specialty match(String requested, List<Specialty> all) {
        if (requested == null || requested.isBlank() || all == null) {
            return null;
        }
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

    /** Maps any known alias to the analyzer's canonical English name. */
    public static String canonicalName(String name) {
        if (name == null) {
            return null;
        }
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

    /** Normalizes Persian orthography and punctuation for alias comparison. */
    public static String key(String value) {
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
                .toLowerCase(Locale.ROOT);
    }
}
