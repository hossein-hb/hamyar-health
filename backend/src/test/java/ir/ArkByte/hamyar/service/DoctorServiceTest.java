package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorNearbyParams;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorPricingRequest;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorPricingResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorProfileResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSearchParams;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateDoctorProfileRequest;
import ir.ArkByte.hamyar.doctor.config.PricingProperties;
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
    @Mock private AuditService auditService;

    private PricingProperties pricingProperties;
    private DoctorService doctorService;

    @BeforeEach
    void setUp() {
        pricingProperties = new PricingProperties();
        doctorService = new DoctorService(doctorRepository, slotRepository, specialtyRepository,
                doctorReviewRepository, doctorMapper, addressService, pricingProperties,
                auditService, Clock.fixed(TestFixtures.NOW, ZoneOffset.UTC), ZoneId.of("Asia/Tehran"));
        lenient().when(doctorMapper.toProfile(any(Doctor.class), nullable(BigDecimal.class),
                nullable(Long.class), nullable(BigDecimal.class), nullable(Instant.class)))
                .thenAnswer(invocation -> new DoctorProfileResponse(
                        ((Doctor) invocation.getArgument(0)).getId(), "Doctor", null, null, null,
                        invocation.getArgument(1), invocation.getArgument(2), true,
                        invocation.getArgument(3), null, invocation.getArgument(4), null, null, "IRT"));
        lenient().doAnswer(invocation -> {
            Doctor doctor = invocation.getArgument(0);
            DoctorPricingRequest request = invocation.getArgument(1);
            doctor.setFeeInPerson(request.inPersonFee());
            doctor.setFeeVirtual(request.virtualFee());
            return null;
        }).when(doctorMapper).applyPricing(any(Doctor.class), any(DoctorPricingRequest.class));
        lenient().when(doctorMapper.toPricing(any(Doctor.class), any(BigDecimal.class),
                        any(BigDecimal.class)))
                .thenAnswer(invocation -> {
                    Doctor doctor = invocation.getArgument(0);
                    return new DoctorPricingResponse(doctor.getId(), doctor.getFeeInPerson(),
                            doctor.getFeeVirtual(), "IRT", invocation.getArgument(1),
                            invocation.getArgument(2));
                });
        lenient().when(doctorRepository.save(any(Doctor.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("a doctor cannot update the registered profile: 403 AUTH-011 and nothing is saved")
    void updateOwnProfileIsRejectedForDoctors() {
        UpdateDoctorProfileRequest request = new UpdateDoctorProfileRequest(5, "new bio",
                "new clinic address", null, null, true, null);

        assertThrows(ForbiddenOperationException.class,
                () -> doctorService.updateOwnProfile(1L, request));

        verifyNoInteractions(doctorRepository, specialtyRepository, addressService);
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

        PageResponse<DoctorProfileResponse> results = doctorService.nearby(new DoctorNearbyParams(
                new BigDecimal("35.7"), new BigDecimal("51.4"), 10), PageRequest.of(0, 20));

        assertEquals(0, results.page());
        assertEquals(20, results.size());
        assertEquals(8, results.totalElements());
        assertEquals(1, results.totalPages());
        assertEquals(8, results.content().size());
        assertEquals(new BigDecimal("4.50"), results.content().getFirst().ratingAverage());
        assertEquals(6L, results.content().getFirst().ratingCount());
        assertEquals(new BigDecimal("0.0"), results.content().getFirst().distanceKm());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(doctorRepository).findNearbyVerified(anyDouble(), anyDouble(), any(BigDecimal.class),
                any(BigDecimal.class), any(BigDecimal.class), any(BigDecimal.class), anyDouble(),
                any(), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(50, pageable.getValue().getPageSize());
        verify(doctorReviewRepository).summarizeApprovedForDoctors(anyCollection());
        verify(doctorReviewRepository, never()).summarizeApproved(anyLong());
    }

    @Test
    @DisplayName("nearby slices the capped result list into the requested page")
    void nearbyPagesWithinTheCap() {
        List<Doctor> capped = doctors(200, 50);
        when(doctorRepository.findNearbyVerified(anyDouble(), anyDouble(), any(BigDecimal.class),
                any(BigDecimal.class), any(BigDecimal.class), any(BigDecimal.class), anyDouble(),
                any(), any(Pageable.class))).thenReturn(capped);
        when(doctorReviewRepository.summarizeApprovedForDoctors(anyCollection()))
                .thenReturn(List.of());
        DoctorNearbyParams params = new DoctorNearbyParams(
                new BigDecimal("35.7"), new BigDecimal("51.4"), 10);

        PageResponse<DoctorProfileResponse> first = doctorService.nearby(params, PageRequest.of(0, 20));
        assertEquals(50, first.totalElements());
        assertEquals(3, first.totalPages());
        assertEquals(20, first.content().size());
        assertEquals(capped.getFirst().getId(), first.content().getFirst().id());

        PageResponse<DoctorProfileResponse> second = doctorService.nearby(params, PageRequest.of(1, 20));
        assertEquals(1, second.page());
        assertEquals(20, second.size());
        assertEquals(50, second.totalElements());
        assertEquals(3, second.totalPages());
        assertEquals(20, second.content().size());
        assertEquals(capped.get(20).getId(), second.content().getFirst().id());

        PageResponse<DoctorProfileResponse> last = doctorService.nearby(params, PageRequest.of(2, 20));
        assertEquals(10, last.content().size());
        assertEquals(capped.get(40).getId(), last.content().getFirst().id());

        PageResponse<DoctorProfileResponse> beyond = doctorService.nearby(params, PageRequest.of(3, 20));
        assertEquals(3, beyond.page());
        assertEquals(20, beyond.size());
        assertEquals(50, beyond.totalElements());
        assertEquals(3, beyond.totalPages());
        assertEquals(0, beyond.content().size());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(doctorRepository, times(4)).findNearbyVerified(anyDouble(), anyDouble(),
                any(BigDecimal.class), any(BigDecimal.class), any(BigDecimal.class),
                any(BigDecimal.class), anyDouble(), any(), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(50, pageable.getValue().getPageSize());
    }

    @Test
    @DisplayName("valid whole-Toman fees are stored, returned with the limits and audited")
    void updatePricingStoresFeesAndRecordsActor() {
        Doctor doctor = doctor();
        when(doctorRepository.findByUserId(20L)).thenReturn(Optional.of(doctor));
        DoctorPricingRequest request = new DoctorPricingRequest(new BigDecimal("500000.00"),
                new BigDecimal("400000"));

        DoctorPricingResponse response = doctorService.updatePricing(20L, request);

        assertEquals(0, response.inPersonFee().compareTo(new BigDecimal("500000")));
        assertEquals(0, response.virtualFee().compareTo(new BigDecimal("400000")));
        assertEquals("IRT", response.currency());
        assertEquals(0, response.minFee().compareTo(new BigDecimal("10000")));
        assertEquals(0, response.maxFee().compareTo(new BigDecimal("10000000")));
        verify(auditService).recordActor(20L);
        verify(doctorRepository).save(doctor);
    }

    @Test
    @DisplayName("null fees are accepted and disable that session type")
    void updatePricingAcceptsNullFees() {
        Doctor doctor = doctor();
        when(doctorRepository.findByUserId(20L)).thenReturn(Optional.of(doctor));

        DoctorPricingResponse response = doctorService.updatePricing(20L,
                new DoctorPricingRequest(new BigDecimal("500000"), null));

        assertEquals(0, response.inPersonFee().compareTo(new BigDecimal("500000")));
        assertNull(response.virtualFee());
        verify(auditService).recordActor(20L);
    }

    @Test
    @DisplayName("zero and negative fees are rejected with 422 VAL-010")
    void updatePricingRejectsZeroAndNegativeFees() {
        when(doctorRepository.findByUserId(20L)).thenReturn(Optional.of(doctor()));

        assertInvalidFee(new DoctorPricingRequest(BigDecimal.ZERO, null), "inPersonFee",
                "10000");
        assertInvalidFee(new DoctorPricingRequest(null, new BigDecimal("-1")), "virtualFee",
                "10000");
        verify(doctorRepository, never()).save(any(Doctor.class));
        verify(auditService, never()).recordActor(anyLong());
    }

    @Test
    @DisplayName("fractional fees are rejected because Toman amounts are whole numbers")
    void updatePricingRejectsFractionalFees() {
        when(doctorRepository.findByUserId(20L)).thenReturn(Optional.of(doctor()));

        assertInvalidFee(new DoctorPricingRequest(new BigDecimal("10000.5"), null),
                "inPersonFee", "عدد صحیح");
        verify(doctorRepository, never()).save(any(Doctor.class));
    }

    @Test
    @DisplayName("fees below min or above max are rejected with the limits in the Persian message")
    void updatePricingRejectsOutOfRangeFees() {
        when(doctorRepository.findByUserId(20L)).thenReturn(Optional.of(doctor()));

        assertInvalidFee(new DoctorPricingRequest(new BigDecimal("9999"), null),
                "inPersonFee", "10000");
        assertInvalidFee(new DoctorPricingRequest(null, new BigDecimal("10000001")),
                "virtualFee", "10000000");
        verify(doctorRepository, never()).save(any(Doctor.class));
    }

    @Test
    @DisplayName("both invalid fees are reported in the same VAL-010 fieldErrors list")
    void updatePricingReportsBothInvalidFields() {
        when(doctorRepository.findByUserId(20L)).thenReturn(Optional.of(doctor()));

        FieldValidationException exception = assertThrows(FieldValidationException.class,
                () -> doctorService.updatePricing(20L,
                        new DoctorPricingRequest(BigDecimal.ZERO, new BigDecimal("100.5"))));

        assertEquals("VAL-010", exception.getCode());
        assertEquals(422, exception.getStatus().value());
        assertEquals(2, exception.getFieldErrors().size());
        assertTrue(exception.getFieldErrors().stream()
                .anyMatch(error -> error.field().equals("inPersonFee")));
        assertTrue(exception.getFieldErrors().stream()
                .anyMatch(error -> error.field().equals("virtualFee")));
    }

    @Test
    @DisplayName("configured min and max properties change the accepted range and GET response")
    void pricingLimitsComeFromProperties() {
        pricingProperties.setMinFeeToman(new BigDecimal("20000"));
        pricingProperties.setMaxFeeToman(new BigDecimal("50000"));
        Doctor doctor = doctor();
        when(doctorRepository.findByUserId(20L)).thenReturn(Optional.of(doctor));

        DoctorPricingResponse response = doctorService.ownPricing(20L);
        assertEquals(0, response.minFee().compareTo(new BigDecimal("20000")));
        assertEquals(0, response.maxFee().compareTo(new BigDecimal("50000")));

        assertInvalidFee(new DoctorPricingRequest(new BigDecimal("19999"), null),
                "inPersonFee", "20000");
        assertInvalidFee(new DoctorPricingRequest(null, new BigDecimal("50001")),
                "virtualFee", "50000");

        DoctorPricingResponse updated = doctorService.updatePricing(20L,
                new DoctorPricingRequest(new BigDecimal("20000"), new BigDecimal("50000")));
        assertEquals(0, updated.inPersonFee().compareTo(new BigDecimal("20000")));
        assertEquals(0, updated.virtualFee().compareTo(new BigDecimal("50000")));
    }

    private void assertInvalidFee(DoctorPricingRequest request, String field, String messagePart) {
        FieldValidationException exception = assertThrows(FieldValidationException.class,
                () -> doctorService.updatePricing(20L, request));
        assertEquals("VAL-010", exception.getCode());
        assertEquals(422, exception.getStatus().value());
        assertTrue(exception.getFieldErrors().stream().anyMatch(error ->
                error.field().equals(field) && error.message().contains(messagePart)),
                exception.getFieldErrors().toString());
    }

    private Doctor doctor() {
        return TestFixtures.doctor(20L, TestFixtures.user(20L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "Cardiology"));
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