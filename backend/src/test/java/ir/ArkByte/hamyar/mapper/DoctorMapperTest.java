package ir.ArkByte.hamyar.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.doctor.api.dto.CreateSlotRequest;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorOwnProfileResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorProfileResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SlotStatus;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateSlotRequest;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

class DoctorMapperTest {

    private final DoctorMapper mapper = new DoctorMapper();

    private final User doctorUser = TestFixtures.user(12L, RoleName.DOCTOR);
    private final Specialty specialty = TestFixtures.specialty(4, "قلب و عروق");
    private final Doctor doctor = TestFixtures.doctor(12L, doctorUser, specialty);

    @Test
    void specialtyAndSummaryAreFullyPopulated() {
        SpecialtyResponse specialtyResponse = mapper.toSpecialty(specialty);
        assertEquals(4, specialtyResponse.id());
        assertEquals("قلب و عروق", specialtyResponse.name());

        DoctorSummaryResponse summary = mapper.toSummary(doctor);

        assertEquals(12L, summary.id());
        assertEquals("کاربر 12", summary.name());
        assertNotNull(summary.specialty());
        TestFixtures.assertNoForbiddenComponents(summary);
    }

    @Test
    void publicProfileCarriesComputedRatingAndDistance() {
        DoctorProfileResponse response = mapper.toProfile(doctor, new BigDecimal("4.5"), 12L,
                new BigDecimal("3.2"), TestFixtures.NOW.plusSeconds(3600));

        assertEquals(12L, response.id());
        assertEquals("کاربر 12", response.name());
        assertNotNull(response.specialty());
        assertEquals(new BigDecimal("4.5"), response.ratingAverage());
        assertEquals(12L, response.ratingCount());
        assertEquals(new BigDecimal("3.2"), response.distanceKm());
        assertEquals(true, response.isAcceptingBookings());
        assertEquals(0, response.inPersonFee().compareTo(new BigDecimal("500000")));
        assertEquals(0, response.virtualFee().compareTo(new BigDecimal("400000")));
        assertEquals("IRT", response.currency());
        TestFixtures.assertNoForbiddenComponents(response);
        assertNoMeetingUrl(response);
    }

    @Test
    void ownProfileAddsVerificationAndCoordinates() {
        DoctorOwnProfileResponse response = mapper.toOwnProfile(doctor, null, null, null);

        assertEquals("user12@example.com", response.email());
        assertEquals("LIC-12345", response.licenseNumber());
        assertNotNull(response.verificationStatus());
        assertNull(response.verifiedAt());
        assertEquals(new BigDecimal("35.700000"), response.latitude());
        assertEquals(new BigDecimal("51.400000"), response.longitude());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void publicSlotNeverExposesTheMeetingUrl() {
        AvailabilitySlot slot = TestFixtures.slot(345L, doctor);

        SlotResponse response = mapper.toSlotResponse(slot, SlotStatus.AVAILABLE);

        assertEquals(345L, response.id());
        assertEquals(true, response.isBookable());
        assertEquals(SlotStatus.AVAILABLE, response.status());
        TestFixtures.assertNoForbiddenComponents(response);
        assertNoMeetingUrl(response);
        assertEquals(7, response.getClass().getRecordComponents().length);
        assertEquals(false, mapper.toSlotResponse(slot, SlotStatus.BOOKED).isBookable());
    }

    @Test
    void doctorSlotAddsMeetingUrlOpenFlagAndBookedAppointment() {
        AvailabilitySlot slot = TestFixtures.slot(345L, doctor);

        DoctorSlotResponse response = mapper.toDoctorSlotResponse(slot, true, 501L);

        assertEquals(345L, response.id());
        assertEquals("https://meet.jit.si/hamyar-345", response.meetingUrl());
        assertEquals(true, response.isOpen());
        assertEquals(501L, response.bookedAppointmentId());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void newSlotFillsEveryMandatoryFieldAndUsesTheResolvedUrl() {
        CreateSlotRequest request = new CreateSlotRequest(TestFixtures.NOW.plusSeconds(3600),
                TestFixtures.NOW.plusSeconds(5400), SlotSessionType.VIRTUAL, null, null,
                "https://meet.jit.si/requested");

        AvailabilitySlot slot = mapper.toNewSlot(request, doctor, "https://meet.jit.si/resolved");

        assertSame(doctor, slot.getDoctor());
        assertEquals(request.startAt(), slot.getStartAt());
        assertEquals(request.endAt(), slot.getEndAt());
        assertEquals(SlotSessionType.VIRTUAL, slot.getSessionType());
        assertEquals("https://meet.jit.si/resolved", slot.getMeetingUrl());
        assertEquals(true, slot.isOpen());
    }

    @Test
    void applySlotUpdateLeavesNullComponentsUnchanged() {
        AvailabilitySlot slot = TestFixtures.slot(345L, doctor);
        var startAt = slot.getStartAt();
        var endAt = slot.getEndAt();
        var sessionType = slot.getSessionType();
        var meetingUrl = slot.getMeetingUrl();

        mapper.applySlotUpdate(slot, new UpdateSlotRequest(null, null, null, null, null, null, null));

        assertEquals(startAt, slot.getStartAt());
        assertEquals(endAt, slot.getEndAt());
        assertEquals(sessionType, slot.getSessionType());
        assertEquals(meetingUrl, slot.getMeetingUrl());
        assertEquals(true, slot.isOpen());
    }

    @Test
    void applySlotUpdateChangesOnlySuppliedComponents() {
        AvailabilitySlot slot = TestFixtures.slot(345L, doctor);

        mapper.applySlotUpdate(slot, new UpdateSlotRequest(null, null, null, null, "Shiraz", null, false));

        assertEquals("Shiraz", slot.getLocationAddress());
        assertEquals(false, slot.isOpen());
        assertEquals(SlotSessionType.VIRTUAL, slot.getSessionType());
    }

    @Test
    void applyProfileUpdateReplacesTheEditableFields() {
        Specialty newSpecialty = TestFixtures.specialty(5, "داخلی");
        var request = new ir.ArkByte.hamyar.doctor.api.dto.UpdateDoctorProfileRequest(5, "bio 2",
                "Shiraz", new BigDecimal("29.600000"), new BigDecimal("52.500000"), false, null);

        mapper.applyProfileUpdate(doctor, request, newSpecialty);

        assertSame(newSpecialty, doctor.getSpecialty());
        assertEquals("bio 2", doctor.getBio());
        assertEquals("Shiraz", doctor.getClinicAddress());
        assertEquals(new BigDecimal("29.600000"), doctor.getLatitude());
        assertEquals(false, doctor.isAcceptingBookings());
    }

    @Test
    void bulkResponseCarriesTheGeneratedCounters() {
        var response = mapper.toBulkCreateResponse(12, 3);

        assertEquals(12, response.createdCount());
        assertEquals(3, response.skippedConflicts());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void mapperHoldsNoPersistenceInfrastructure() {
        TestFixtures.assertNoPersistenceFields(DoctorMapper.class);
    }

    private static void assertNoMeetingUrl(Object response) {
        for (var component : response.getClass().getRecordComponents()) {
            assertEquals(false, component.getName().equals("meetingUrl"),
                    response.getClass().getSimpleName() + " exposes meetingUrl");
        }
    }
}
