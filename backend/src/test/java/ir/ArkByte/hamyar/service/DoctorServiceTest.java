package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.appointment.repository.DoctorReviewRepository;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorNearbyParams;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorProfileResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSearchParams;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.doctor.service.DoctorService;
import ir.ArkByte.hamyar.location.service.AddressService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.domain.RoleName;

@ExtendWith(MockitoExtension.class)
class DoctorServiceTest {

    @Mock private DoctorRepository doctorRepository;
    @Mock private AvailabilitySlotRepository slotRepository;
    @Mock private SpecialtyRepository specialtyRepository;
    @Mock private DoctorReviewRepository doctorReviewRepository;
    @Mock private DoctorMapper doctorMapper;
    @Mock private AddressService addressService;

    private DoctorService doctorService;

    @BeforeEach
    void setUp() {
        doctorService = new DoctorService(doctorRepository, slotRepository, specialtyRepository,
                doctorReviewRepository, doctorMapper, addressService,
                Clock.fixed(TestFixtures.NOW, ZoneOffset.UTC), ZoneId.of("Asia/Tehran"));
        lenient().when(doctorMapper.toProfile(any(Doctor.class), nullable(BigDecimal.class),
                nullable(Long.class), nullable(BigDecimal.class), nullable(Instant.class)))
                .thenAnswer(invocation -> new DoctorProfileResponse(
                        ((Doctor) invocation.getArgument(0)).getId(), "Doctor", null, null, null,
                        invocation.getArgument(1), invocation.getArgument(2), true,
                        invocation.getArgument(3), null, invocation.getArgument(4)));
    }

    @Test
    @DisplayName("the doctor list carries the earliest bookable slot of each doctor")
    void searchCarriesFirstAvailableSlot() {
        List<Doctor> doctors = doctors(1, 2);
        Instant firstFree = TestFixtures.NOW.plusSeconds(3 * 86400);
        when(doctorRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(doctors));
        when(doctorReviewRepository.summarizeApprovedForDoctors(anyCollection()))
                .thenReturn(List.of());
        when(slotRepository.findFirstAvailableSlots(anyCollection(), any(Instant.class), anyList()))
                .thenReturn(List.of(new FirstSlot(1L, firstFree)));

        var page = doctorService.search(new DoctorSearchParams(null, null, null, null,
                null, null, null), PageRequest.of(0, 20));

        assertEquals(firstFree, page.content().getFirst().firstAvailableSlot());
        assertNull(page.content().get(1).firstAvailableSlot());
    }

    @Test
    @DisplayName("a doctor without any bookable slot reports no first available slot")
    void searchReportsNoFirstAvailableSlotWhenEverythingIsTaken() {
        List<Doctor> doctors = doctors(1, 1);
        when(doctorRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(doctors));
        when(doctorReviewRepository.summarizeApprovedForDoctors(anyCollection()))
                .thenReturn(List.of());
        when(slotRepository.findFirstAvailableSlots(anyCollection(), any(Instant.class), anyList()))
                .thenReturn(List.of());

        var page = doctorService.search(new DoctorSearchParams(null, null, null, null,
                null, null, null), PageRequest.of(0, 20));

        assertNull(page.content().getFirst().firstAvailableSlot());
    }

    /** Projection row returned by {@link AvailabilitySlotRepository#findFirstAvailableSlots}. */
    private record FirstSlot(Long doctorId, Instant firstStart)
            implements AvailabilitySlotRepository.FirstAvailableSlot {

        @Override
        public Long getDoctorId() {
            return doctorId;
        }

        @Override
        public Instant getFirstStart() {
            return firstStart;
        }
    }

    @Test
    @DisplayName("search runs one batch rating query for both small and large result pages")
    void searchRatingQueryCountDoesNotGrowWithPageSize() {
        List<Doctor> smallPage = doctors(1, 1);
        List<Doctor> largePage = doctors(100, 12);
        DoctorReviewRepository.RatingSummaryByDoctor smallRating = summary(1L, 4.245, 2);
        DoctorReviewRepository.RatingSummaryByDoctor largeRating = summary(100L, 4.75, 4);
        when(doctorRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(smallPage), new PageImpl<>(largePage));
        when(doctorReviewRepository.summarizeApprovedForDoctors(anyCollection()))
                .thenReturn(List.of(smallRating), List.of(largeRating));
        DoctorSearchParams filters = new DoctorSearchParams(null, null, null, null,
                null, null, null);

        var oneResult = doctorService.search(filters, PageRequest.of(0, 20));
        var manyResults = doctorService.search(filters, PageRequest.of(0, 20));

        assertEquals(1, oneResult.content().size());
        assertEquals(new BigDecimal("4.25"), oneResult.content().getFirst().ratingAverage());
        assertEquals(2L, oneResult.content().getFirst().ratingCount());
        assertEquals(12, manyResults.content().size());
        assertEquals(new BigDecimal("4.75"), manyResults.content().getFirst().ratingAverage());
        assertEquals(4L, manyResults.content().getFirst().ratingCount());
        assertEquals(null, manyResults.content().get(1).ratingAverage());

        ArgumentCaptor<Collection<Long>> doctorIds = ArgumentCaptor.forClass(Collection.class);
        verify(doctorReviewRepository, times(2)).summarizeApprovedForDoctors(doctorIds.capture());
        assertEquals(1, doctorIds.getAllValues().get(0).size());
        assertEquals(12, doctorIds.getAllValues().get(1).size());
        verify(doctorReviewRepository, never()).summarizeApproved(anyLong());
    }

    @Test
    @DisplayName("nearby runs one batch rating query for the complete result list")
    void nearbyLoadsRatingsInOneBatch() {
        List<Doctor> doctors = doctors(200, 8);
        DoctorReviewRepository.RatingSummaryByDoctor rating = summary(200L, 4.5, 6);
        when(doctorRepository.findNearbyVerified(anyDouble(), anyDouble(), any(BigDecimal.class),
                any(BigDecimal.class), any(BigDecimal.class), any(BigDecimal.class), anyDouble(),
                any(), any(Pageable.class))).thenReturn(doctors);
        when(doctorReviewRepository.summarizeApprovedForDoctors(anyCollection()))
                .thenReturn(List.of(rating));

        List<DoctorProfileResponse> results = doctorService.nearby(new DoctorNearbyParams(
                new BigDecimal("35.7"), new BigDecimal("51.4"), 10));

        assertEquals(8, results.size());
        assertEquals(new BigDecimal("4.50"), results.getFirst().ratingAverage());
        assertEquals(6L, results.getFirst().ratingCount());
        assertEquals(new BigDecimal("0.0"), results.getFirst().distanceKm());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(doctorRepository).findNearbyVerified(anyDouble(), anyDouble(), any(BigDecimal.class),
                any(BigDecimal.class), any(BigDecimal.class), any(BigDecimal.class), anyDouble(),
                any(), pageable.capture());
        assertEquals(50, pageable.getValue().getPageSize());
        verify(doctorReviewRepository).summarizeApprovedForDoctors(anyCollection());
        verify(doctorReviewRepository, never()).summarizeApproved(anyLong());
    }

    private List<Doctor> doctors(long firstId, int count) {
        List<Doctor> doctors = new ArrayList<>();
        for (long id = firstId; id < firstId + count; id++) {
            User user = TestFixtures.user(id, RoleName.DOCTOR);
            doctors.add(TestFixtures.doctor(id, user, TestFixtures.specialty(1, "Cardiology")));
        }
        return doctors;
    }

    private DoctorReviewRepository.RatingSummaryByDoctor summary(Long doctorId, Double average,
                                                                  long count) {
        DoctorReviewRepository.RatingSummaryByDoctor summary =
                org.mockito.Mockito.mock(DoctorReviewRepository.RatingSummaryByDoctor.class);
        when(summary.getDoctorId()).thenReturn(doctorId);
        when(summary.getAverage()).thenReturn(average);
        when(summary.getReviewCount()).thenReturn(count);
        return summary;
    }
}