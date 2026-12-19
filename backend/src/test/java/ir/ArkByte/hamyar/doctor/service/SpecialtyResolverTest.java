package ir.ArkByte.hamyar.doctor.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.support.TestFixtures;

class SpecialtyResolverTest {

    private static List<Specialty> persianSpecialties() {
        return List.of(
                TestFixtures.specialty(1, "پزشکی عمومی"),
                TestFixtures.specialty(2, "بیماری‌های داخلی"),
                TestFixtures.specialty(3, "قلب و عروق"),
                TestFixtures.specialty(4, "مغز و اعصاب"),
                TestFixtures.specialty(5, "پوست و مو"),
                TestFixtures.specialty(6, "ارتوپدی"),
                TestFixtures.specialty(7, "گوش، حلق و بینی"),
                TestFixtures.specialty(8, "گوارش"),
                TestFixtures.specialty(9, "روان‌پزشکی"),
                TestFixtures.specialty(10, "کودکان"));
    }

    @Test
    void canonicalAnalyzerNamesResolveToPersianRowsAndIds() {
        SpecialtyRepository repository = mock(SpecialtyRepository.class);
        when(repository.findAllByOrderByNameAsc()).thenReturn(persianSpecialties());
        SpecialtyResolver resolver = new SpecialtyResolver(repository);

        Optional<Specialty> cardiology = resolver.resolve("Cardiology");
        Optional<Specialty> ent = resolver.resolve("Ear, Nose and Throat");

        assertTrue(cardiology.isPresent());
        assertEquals(3, cardiology.get().getId());
        assertEquals("قلب و عروق", cardiology.get().getName());
        assertTrue(ent.isPresent());
        assertEquals(7, ent.get().getId());
        assertEquals("گوش، حلق و بینی", ent.get().getName());
    }

    @Test
    void persianDisplayNamesAndOrthographicVariantsAlsoResolve() {
        SpecialtyRepository repository = mock(SpecialtyRepository.class);
        when(repository.findAllByOrderByNameAsc()).thenReturn(persianSpecialties());
        SpecialtyResolver resolver = new SpecialtyResolver(repository);

        assertEquals(4, resolver.resolve("مغز و اعصاب").orElseThrow().getId());
        assertEquals(9, resolver.resolve("روان پزشکی").orElseThrow().getId());
        assertEquals(2, resolver.resolve("بیماری های داخلی").orElseThrow().getId());
    }

    @Test
    void unknownOrBlankNamesResolveToEmpty() {
        SpecialtyRepository repository = mock(SpecialtyRepository.class);
        when(repository.findAllByOrderByNameAsc()).thenReturn(persianSpecialties());
        SpecialtyResolver resolver = new SpecialtyResolver(repository);

        assertNull(resolver.resolve("ناموجود").orElse(null));
        assertNull(resolver.resolve(" ").orElse(null));
        assertNull(resolver.resolve(null).orElse(null));
    }
}
