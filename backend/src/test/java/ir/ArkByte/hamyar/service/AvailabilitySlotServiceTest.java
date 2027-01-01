package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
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

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.service.AppointmentExpiryLockService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.dto.BulkCreateSlotsRequest;
import ir.ArkByte.hamyar.doctor.api.dto.BulkCreateSlotsResponse;
import ir.ArkByte.hamyar.doctor.api.dto.CreateSlotRequest;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SlotStatus;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateSlotRequest;
import ir.ArkByte.hamyar.doctor.api.dto.WeekDay;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.service.AvailabilitySlotService;
import ir.ArkByte.hamyar.doctor.service.MeetingUrlGenerator;
import ir.ArkByte.hamyar.location.domain.Address;
import ir.ArkByte.hamyar.location.repository.AddressRepository;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.config.SelfHostedJitsiProperties;
import ir.ArkByte.hamyar.video.service.SelfHostedJitsiRoomService;

/** Overlap rules of slot editing, next-available and provider-aware meeting URL handling. */
@ExtendWith(MockitoExtension.class)
class AvailabilitySlotServiceTest {

    private static final long DOCTOR_USER_ID = 20L;
    private static final long DOCTOR_ID = 20L;
    private static final String DOMAIN = "meet.example.test";
    private static final String SECRET =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String EXISTING_ROOM = "jitsi-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";
    private static final String SELF_HOSTED_URL = "https://" + DOMAIN + "/" + EXISTING_ROOM;
    private static final String MANUAL_URL = "https://clinic.example.test/room/7";
    private static final long OTHER_DOCTOR_USER_ID = 99L;

    @Mock private AvailabilitySlotRepository slotRepository;
    @Mock private DoctorRepository doctorRepository;
    @Mock private AddressRepository addressRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AppointmentExpiryLockService appointmentExpiryLockService;

    private AvailabilitySlotService slotService;
    private JaasProperties jaasProperties;
    private SelfHostedJitsiProperties selfHostedProperties;
    private MeetingUrlGenerator meetingUrlGenerator;
    private Doctor doctor;

    @BeforeEach
    void setUp() {
        jaasProperties = new JaasProperties();
        jaasProperties.setAppId("test-app");
        meetingUrlGenerator = new MeetingUrlGenerator(jaasProperties);
        selfHostedProperties = new SelfHostedJitsiProperties();
        SelfHostedJitsiRoomService selfHostedRoomService = new SelfHostedJitsiRoomService(
                selfHostedProperties, slotRepository, meetingUrlGenerator);
        slotService = new AvailabilitySlotService(slotRepository, doctorRepository,
                addressRepository, appointmentRepository, appointmentExpiryLockService,
                new DoctorMapper(), meetingUrlGenerator,
                jaasProperties, selfHostedProperties, selfHostedRoomService,
                Clock.fixed(TestFixtures.NOW, ZoneOffset.UTC), ZoneOffset.UTC);

        User doctorUser = TestFixtures.user(DOCTOR_USER_ID, RoleName.DOCTOR);
        doctor = TestFixtures.doctor(DOCTOR_ID, doctorUser, TestFixtures.specialty(3, "Cardiology"));
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        lenient().when(slotRepository.save(any(AvailabilitySlot.class)))
                .thenAnswer(call -> call.getArgument(0));
        lenient().when(slotRepository.saveAll(anyList()))
                .thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("editing a slot onto another open slot is a 409 BIZ-003 overlap")
    void updateRejectsOverlapWithAnotherOpenSlot() {
        AvailabilitySlot mine = TestFixtures.slot(5L, doctor);
        mine.setStartAt(TestFixtures.NOW.plusSeconds(10 * 86400));
        mine.setEndAt(TestFixtures.NOW.plusSeconds(10 * 86400 + 1800));
        AvailabilitySlot other = TestFixtures.slot(6L, doctor);

        when(slotRepository.findByIdAndDoctorUserIdForUpdate(5L, DOCTOR_USER_ID))
                .thenReturn(Optional.of(mine));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(false);
        when(slotRepository.findOverlapping(eq(20L), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(mine, other));

        assertThrows(ConflictException.class, () -> slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(other.getStartAt(), other.getEndAt(), null, null, null, null, null)));
    }

    @Test
    @DisplayName("editing a slot that only overlaps itself is allowed")
    void updateIgnoresTheSlotItself() {
        AvailabilitySlot mine = TestFixtures.slot(5L, doctor);
        when(slotRepository.findByIdAndDoctorUserIdForUpdate(5L, DOCTOR_USER_ID))
                .thenReturn(Optional.of(mine));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(false);
        when(slotRepository.findOverlapping(eq(20L), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(mine));

        assertEquals(5L, slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(null, null, null, null, null, null, null)).id().longValue());
    }

    @Test
    @DisplayName("the public list tells an available window from a booked, closed or past one")
    void publicListCarriesTheSlotStatus() {
        AvailabilitySlot free = slotAt(5L, TestFixtures.NOW.plusSeconds(3600), true);
        AvailabilitySlot booked = slotAt(6L, TestFixtures.NOW.plusSeconds(5400), true);
        AvailabilitySlot closed = slotAt(7L, TestFixtures.NOW.plusSeconds(7200), false);
        AvailabilitySlot past = slotAt(8L, TestFixtures.NOW.minusSeconds(3600), true);

        when(doctorRepository.findByIdAndVerificationStatus(20L, DoctorVerificationStatus.VERIFIED))
                .thenReturn(Optional.of(doctor));
        when(slotRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(past, free, booked, closed), PageRequest.of(0, 20), 4));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(false);
        when(appointmentRepository.existsActiveBySlotIdAt(eq(6L), anyList(), any())).thenReturn(true);
        when(appointmentRepository.existsActiveBySlotIdAt(eq(7L), anyList(), any())).thenReturn(false);

        PageResponse<SlotResponse> page = slotService.listPublicSlots(20L, null, true,
                PageRequest.of(0, 20));
        List<SlotResponse> slots = page.content();
        assertEquals(4, page.totalElements());

        assertEquals(List.of(SlotStatus.PAST, SlotStatus.AVAILABLE, SlotStatus.BOOKED,
                SlotStatus.UNAVAILABLE), slots.stream().map(SlotResponse::status).toList());
        assertTrue(slots.get(1).isBookable());
        assertFalse(slots.get(2).isBookable());
    }

    @Test
    @DisplayName("next-available skips slots that already hold an active appointment")
    void nextAvailableSkipsBookedSlots() {
        AvailabilitySlot booked = TestFixtures.slot(5L, doctor);
        AvailabilitySlot free = TestFixtures.slot(6L, doctor);
        when(doctorRepository.findByIdAndVerificationStatus(20L, DoctorVerificationStatus.VERIFIED))
                .thenReturn(Optional.of(doctor));
        when(slotRepository.findNextOpen(eq(20L), any(Instant.class), anyList(), any(Pageable.class)))
                .thenReturn(List.of(booked, free));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(true);
        when(appointmentRepository.existsActiveBySlotIdAt(eq(6L), anyList(), any())).thenReturn(false);

        Optional<SlotResponse> next = slotService.nextAvailable(20L, ConsultationType.VIRTUAL);

        assertEquals(6L, next.orElseThrow().id().longValue());
    }

    @Test
    @DisplayName("a doctor can edit a slot whose unpaid hold has expired")
    void updateAllowsSlotWithExpiredHold() {
        AvailabilitySlot mine = TestFixtures.slot(5L, doctor);
        when(slotRepository.findByIdAndDoctorUserIdForUpdate(5L, DOCTOR_USER_ID))
                .thenReturn(Optional.of(mine));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(false);
        when(slotRepository.findOverlapping(eq(20L), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(mine));

        slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(TestFixtures.NOW.plusSeconds(5 * 86400),
                        TestFixtures.NOW.plusSeconds(5 * 86400 + 1800), null, null, null, null, null));

        verify(appointmentExpiryLockService).expireDue(5L, null, null, TestFixtures.NOW);
        verify(appointmentRepository).existsActiveBySlotIdAt(eq(5L), anyList(), eq(TestFixtures.NOW));
    }

    @Test
    @DisplayName("a doctor cannot structurally edit a slot with an open unpaid hold")
    void updateRejectsSlotWithOpenHold() {
        AvailabilitySlot mine = TestFixtures.slot(5L, doctor);
        when(slotRepository.findByIdAndDoctorUserIdForUpdate(5L, DOCTOR_USER_ID))
                .thenReturn(Optional.of(mine));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(true);

        assertThrows(ConflictException.class, () -> slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(TestFixtures.NOW.plusSeconds(5 * 86400),
                        TestFixtures.NOW.plusSeconds(5 * 86400 + 1800), null, null, null, null, null)));
        verify(appointmentExpiryLockService).expireDue(5L, null, null, TestFixtures.NOW);
    }

    @Test
    @DisplayName("slot update locks the owned slot row before expiring its due holds")
    void updateLocksSlotBeforeExpiringHolds() {
        AvailabilitySlot mine = TestFixtures.slot(5L, doctor);
        when(slotRepository.findByIdAndDoctorUserIdForUpdate(5L, DOCTOR_USER_ID))
                .thenReturn(Optional.of(mine));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(false);
        when(slotRepository.findOverlapping(eq(20L), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(mine));

        slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(null, null, null, null, null, null, null));

        var order = inOrder(slotRepository, appointmentExpiryLockService);
        order.verify(slotRepository).findByIdAndDoctorUserIdForUpdate(5L, DOCTOR_USER_ID);
        order.verify(appointmentExpiryLockService).expireDue(5L, null, null, TestFixtures.NOW);
        verify(slotRepository, never()).findByIdAndDoctorUserId(5L, DOCTOR_USER_ID);
    }

    @Test
    @DisplayName("updating a missing slot keeps the 404 not-found behavior")
    void updateMissingSlotIsNotFound() {
        when(slotRepository.findByIdAndDoctorUserIdForUpdate(404L, DOCTOR_USER_ID))
                .thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class,
                () -> slotService.update(DOCTOR_USER_ID, 404L,
                        new UpdateSlotRequest(null, null, null, null, null, null, null)));

        assertEquals("بازه یافت نشد", exception.getMessage());
        verify(appointmentExpiryLockService, never()).expireDue(any(), any(), any(), any());
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("slot update rejects a slot that is not owned by the calling doctor")
    void updateRejectsUnownedSlot() {
        when(slotRepository.findByIdAndDoctorUserIdForUpdate(5L, OTHER_DOCTOR_USER_ID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> slotService.update(
                OTHER_DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(null, null, null, null, null, null, null)));

        verify(appointmentExpiryLockService, never()).expireDue(any(), any(), any(), any());
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("a doctor can delete a slot whose unpaid hold has expired")
    void deleteAllowsSlotWithExpiredHold() {
        AvailabilitySlot mine = TestFixtures.slot(5L, doctor);
        when(slotRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(mine));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(false);
        when(appointmentRepository.existsDependentExpiredForSlot(5L)).thenReturn(false);
        when(appointmentRepository.existsBySlotId(5L)).thenReturn(false);

        slotService.delete(DOCTOR_USER_ID, 5L);

        verify(appointmentExpiryLockService).expireDue(5L, null, null, TestFixtures.NOW);
        verify(appointmentRepository).deleteExpiredForSlot(5L);
        verify(slotRepository).delete(mine);
    }

    @Test
    @DisplayName("a doctor cannot delete a slot with an expired hold that has dependent records")
    void deleteRejectsSlotWithDependentExpiredHold() {
        AvailabilitySlot mine = TestFixtures.slot(5L, doctor);
        when(slotRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(mine));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(false);
        when(appointmentRepository.existsDependentExpiredForSlot(5L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> slotService.delete(DOCTOR_USER_ID, 5L));

        verify(appointmentRepository, never()).deleteExpiredForSlot(5L);
        verify(slotRepository, never()).delete(mine);
    }

    @Test
    @DisplayName("a doctor cannot delete a slot with an open unpaid hold")
    void deleteRejectsSlotWithOpenHold() {
        AvailabilitySlot mine = TestFixtures.slot(5L, doctor);
        when(slotRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(mine));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(true);

        assertThrows(ConflictException.class, () -> slotService.delete(DOCTOR_USER_ID, 5L));

        verify(appointmentRepository, never()).deleteExpiredForSlot(5L);
        verify(slotRepository, never()).delete(mine);
    }

    // ------------------------------------------------------------------ slot URL by provider mode

    @Test
    @DisplayName("JaaS VIRTUAL creation still generates a JaaS room URL")
    void jaasVirtualCreationGeneratesUrl() {
        enableJaas();

        DoctorSlotResponse response = createSlot(SlotSessionType.VIRTUAL, null, null);

        assertNotNull(response.meetingUrl());
        assertTrue(response.meetingUrl().matches(
                "^https://8x8\\.vc/test-app/hamyar-[0-9a-f]{32}$"), response.meetingUrl());
    }

    @Test
    @DisplayName("JaaS BOTH creation still keeps the address and generates a JaaS room URL")
    void jaasBothCreationGeneratesUrlAndKeepsAddress() {
        enableJaas();

        DoctorSlotResponse response = createSlot(SlotSessionType.BOTH, "Clinic address", null);

        assertEquals("Clinic address", response.locationAddress());
        assertTrue(response.meetingUrl().matches(
                "^https://8x8\\.vc/test-app/hamyar-[0-9a-f]{32}$"), response.meetingUrl());
    }

    @Test
    @DisplayName("JaaS bulk creation still shares one generated URL across the batch")
    void jaasBulkCreationSharesOneGeneratedUrl() {
        enableJaas();

        List<AvailabilitySlot> created = bulkCreate(SlotSessionType.VIRTUAL, null, null);

        String shared = created.getFirst().getMeetingUrl();
        assertNotNull(shared);
        assertTrue(shared.matches("^https://8x8\\.vc/test-app/hamyar-[0-9a-f]{32}$"), shared);
        assertTrue(created.stream().allMatch(slot -> shared.equals(slot.getMeetingUrl())));
    }

    @Test
    @DisplayName("Self-hosted VIRTUAL creation without a URL leaves the slot unsettled")
    void selfHostedVirtualCreationStoresNull() {
        enableSelfHosted();

        DoctorSlotResponse response = createSlot(SlotSessionType.VIRTUAL, null, null);

        assertNull(response.meetingUrl());
    }

    @Test
    @DisplayName("Self-hosted BOTH creation without a URL leaves the slot unsettled and keeps the address")
    void selfHostedBothCreationStoresNull() {
        enableSelfHosted();

        DoctorSlotResponse response = createSlot(SlotSessionType.BOTH, "Clinic address", null);

        assertEquals("Clinic address", response.locationAddress());
        assertNull(response.meetingUrl());
    }

    @Test
    @DisplayName("Self-hosted bulk creation leaves every generated slot unsettled")
    void selfHostedBulkCreationStoresNullForEachSlot() {
        enableSelfHosted();

        List<AvailabilitySlot> created = bulkCreate(SlotSessionType.BOTH, "Clinic address", null);

        assertEquals(2, created.size());
        assertTrue(created.stream().allMatch(slot -> slot.getMeetingUrl() == null));
    }

    @Test
    @DisplayName("with both providers disabled VIRTUAL and BOTH creation stays unsettled")
    void bothDisabledCreationStoresNull() {
        assertNull(createSlot(SlotSessionType.VIRTUAL, null, null).meetingUrl());
        assertNull(createSlot(SlotSessionType.BOTH, "Clinic address", null).meetingUrl());
    }

    @Test
    @DisplayName("a supplied manual URL is preserved under Self-hosted and both-disabled modes")
    void manualUrlIsPreserved() {
        enableSelfHosted();
        assertEquals(MANUAL_URL, createSlot(SlotSessionType.VIRTUAL, null, MANUAL_URL).meetingUrl());

        selfHostedProperties.setEnabled(false);
        assertEquals(MANUAL_URL,
                createSlot(SlotSessionType.BOTH, "Clinic address", MANUAL_URL).meetingUrl());
    }

    @Test
    @DisplayName("IN_PERSON creation still stores no meeting URL")
    void inPersonCreationStoresNull() {
        enableSelfHosted();

        DoctorSlotResponse response = createSlot(SlotSessionType.IN_PERSON, "Clinic address", null);

        assertEquals("Clinic address", response.locationAddress());
        assertNull(response.meetingUrl());
    }

    @Test
    @DisplayName("update never generates a JaaS URL for an empty slot under Self-hosted or both-disabled")
    void updateDoesNotGenerateJaasUrlOutsideJaasMode() {
        AvailabilitySlot disabledSlot = stubUpdateSlot(5L, null);
        slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(null, null, null, null, null, null, null));
        assertNull(disabledSlot.getMeetingUrl());

        enableSelfHosted();
        AvailabilitySlot selfHostedSlot = stubUpdateSlot(6L, null);
        slotService.update(DOCTOR_USER_ID, 6L,
                new UpdateSlotRequest(null, null, null, null, null, null, null));
        assertNull(selfHostedSlot.getMeetingUrl());
    }

    @Test
    @DisplayName("under Self-hosted a managed room URL cannot be replaced with another URL")
    void managedSelfHostedUrlCannotBeReplaced() {
        enableSelfHosted();
        AvailabilitySlot slot = stubUpdateSlot(5L, SELF_HOSTED_URL);

        BusinessRuleViolationException failure = assertThrows(BusinessRuleViolationException.class,
                () -> slotService.update(DOCTOR_USER_ID, 5L,
                        new UpdateSlotRequest(null, null, null, null, null, MANUAL_URL, null)));

        assertEquals("BIZ-010", failure.getCode());
        assertEquals(SELF_HOSTED_URL, slot.getMeetingUrl());
        verify(slotRepository, never()).save(slot);
    }

    @Test
    @DisplayName("a managed Self-hosted URL cannot be erased by changing to IN_PERSON with an omitted URL")
    void managedSelfHostedUrlCannotBeErasedByInPersonWithOmittedUrl() {
        enableSelfHosted();
        AvailabilitySlot slot = stubUpdateSlot(5L, SELF_HOSTED_URL);

        BusinessRuleViolationException failure = assertThrows(BusinessRuleViolationException.class,
                () -> slotService.update(DOCTOR_USER_ID, 5L, new UpdateSlotRequest(null, null,
                        SlotSessionType.IN_PERSON, null, "Clinic address", null, null)));

        assertEquals("BIZ-010", failure.getCode());
        assertEquals(SELF_HOSTED_URL, slot.getMeetingUrl());
        assertEquals(SlotSessionType.VIRTUAL, slot.getSessionType());
        verify(slotRepository, never()).save(slot);
    }

    @Test
    @DisplayName("a managed Self-hosted URL cannot be erased by changing to IN_PERSON with explicit null")
    void managedSelfHostedUrlCannotBeErasedByInPersonWithNullUrl() {
        enableSelfHosted();
        AvailabilitySlot slot = stubUpdateSlot(5L, SELF_HOSTED_URL);

        BusinessRuleViolationException failure = assertThrows(BusinessRuleViolationException.class,
                () -> slotService.update(DOCTOR_USER_ID, 5L, new UpdateSlotRequest(null, null,
                        SlotSessionType.IN_PERSON, null, "Clinic address", null, null)));

        assertEquals("BIZ-010", failure.getCode());
        assertEquals(SELF_HOSTED_URL, slot.getMeetingUrl());
        verify(slotRepository, never()).save(slot);
    }

    @Test
    @DisplayName("a managed Self-hosted URL cannot be replaced while changing to IN_PERSON")
    void managedSelfHostedUrlCannotBeReplacedByInPersonWithUrl() {
        enableSelfHosted();
        AvailabilitySlot slot = stubUpdateSlot(5L, SELF_HOSTED_URL);

        BusinessRuleViolationException failure = assertThrows(BusinessRuleViolationException.class,
                () -> slotService.update(DOCTOR_USER_ID, 5L, new UpdateSlotRequest(null, null,
                        SlotSessionType.IN_PERSON, null, "Clinic address", MANUAL_URL, null)));

        assertEquals("BIZ-010", failure.getCode());
        assertEquals(SELF_HOSTED_URL, slot.getMeetingUrl());
        verify(slotRepository, never()).save(slot);
    }

    @Test
    @DisplayName("under Self-hosted the same managed room URL is accepted idempotently")
    void sameManagedSelfHostedUrlIsAccepted() {
        enableSelfHosted();
        AvailabilitySlot slot = stubUpdateSlot(5L, SELF_HOSTED_URL);

        assertDoesNotThrow(() -> slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(null, null, null, null, null, SELF_HOSTED_URL, null)));

        assertEquals(SELF_HOSTED_URL, slot.getMeetingUrl());
        verify(slotRepository).save(slot);
    }

    @Test
    @DisplayName("an omitted or null update URL never erases a managed Self-hosted room URL")
    void omittedUrlKeepsManagedSelfHostedUrl() {
        enableSelfHosted();
        AvailabilitySlot slot = stubUpdateSlot(5L, SELF_HOSTED_URL);

        slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(null, null, null, null, null, null, null));

        assertEquals(SELF_HOSTED_URL, slot.getMeetingUrl());
        verify(slotRepository).save(slot);
    }

    @Test
    @DisplayName("manual URL editing is unchanged under Self-hosted")
    void manualUrlEditingIsUnchanged() {
        enableSelfHosted();
        AvailabilitySlot slot = stubUpdateSlot(5L, MANUAL_URL);

        slotService.update(DOCTOR_USER_ID, 5L, new UpdateSlotRequest(null, null, null, null, null,
                "https://clinic.example.test/room/8", null));
        assertEquals("https://clinic.example.test/room/8", slot.getMeetingUrl());

        slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(null, null, null, null, null, null, null));
        assertEquals("https://clinic.example.test/room/8", slot.getMeetingUrl());
        verify(slotRepository, times(2)).save(slot);
    }

    @Test
    @DisplayName("JaaS URL editing behavior remains unchanged")
    void jaasUrlEditingBehaviorIsUnchanged() {
        enableJaas();
        AvailabilitySlot slot = stubUpdateSlot(5L,
                "https://8x8.vc/test-app/hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60");

        slotService.update(DOCTOR_USER_ID, 5L, new UpdateSlotRequest(null, null, null, null, null,
                "https://clinic.example.test/room/8", null));

        assertEquals("https://clinic.example.test/room/8", slot.getMeetingUrl());
    }

    @Test
    @DisplayName("JaaS update still generates an empty URL and still allows manual URL edits")
    void jaasUpdateBehaviorIsUnchanged() {
        enableJaas();
        AvailabilitySlot emptySlot = stubUpdateSlot(5L, null);
        slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(null, null, null, null, null, null, null));
        assertNotNull(emptySlot.getMeetingUrl());
        assertTrue(emptySlot.getMeetingUrl().matches(
                "^https://8x8\\.vc/test-app/hamyar-[0-9a-f]{32}$"), emptySlot.getMeetingUrl());

        AvailabilitySlot manualSlot = stubUpdateSlot(6L, MANUAL_URL);
        slotService.update(DOCTOR_USER_ID, 6L, new UpdateSlotRequest(null, null, null, null, null,
                "https://clinic.example.test/room/8", null));
        assertEquals("https://clinic.example.test/room/8", manualSlot.getMeetingUrl());
    }

    // ------------------------------------------------------------------ saved address links

    @Test
    @DisplayName("create with an owned addressId links the address and snapshots its text")
    void createWithAddressIdSnapshotsTextAndLinksAddress() {
        Address saved = savedAddress(77L);
        when(addressRepository.findByIdAndDoctorId(77L, DOCTOR_ID))
                .thenReturn(Optional.of(saved));

        DoctorSlotResponse response = createSlot(SlotSessionType.IN_PERSON, null, null, 77L);

        assertEquals("ونک, خیابان ولیعصر", response.locationAddress());
        ArgumentCaptor<AvailabilitySlot> captor = ArgumentCaptor.forClass(AvailabilitySlot.class);
        verify(slotRepository).save(captor.capture());
        assertSame(saved, captor.getValue().getAddress());
        assertEquals("ونک, خیابان ولیعصر", captor.getValue().getLocationAddress());
        assertNull(response.meetingUrl());
    }

    @Test
    @DisplayName("create with only legacy locationAddress keeps free text and no address link")
    void createWithLegacyAddressLeavesAddressNull() {
        DoctorSlotResponse response = createSlot(SlotSessionType.IN_PERSON, "Legacy clinic", null);

        assertEquals("Legacy clinic", response.locationAddress());
        ArgumentCaptor<AvailabilitySlot> captor = ArgumentCaptor.forClass(AvailabilitySlot.class);
        verify(slotRepository).save(captor.capture());
        assertNull(captor.getValue().getAddress());
        assertEquals("Legacy clinic", captor.getValue().getLocationAddress());
    }

    @Test
    @DisplayName("create with both addressId and locationAddress lets addressId win silently")
    void createWithBothAddressFieldsPrefersAddressId() {
        Address saved = savedAddress(77L);
        when(addressRepository.findByIdAndDoctorId(77L, DOCTOR_ID))
                .thenReturn(Optional.of(saved));

        DoctorSlotResponse response = createSlot(SlotSessionType.BOTH, "Ignored legacy text", null,
                77L);

        assertEquals("ونک, خیابان ولیعصر", response.locationAddress());
        ArgumentCaptor<AvailabilitySlot> captor = ArgumentCaptor.forClass(AvailabilitySlot.class);
        verify(slotRepository).save(captor.capture());
        assertSame(saved, captor.getValue().getAddress());
    }

    @Test
    @DisplayName("create with another doctor's addressId is 404 RES-001")
    void createWithOtherDoctorsAddressIsNotFound() {
        when(addressRepository.findByIdAndDoctorId(88L, DOCTOR_ID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> createSlot(SlotSessionType.IN_PERSON, null, null, 88L));

        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("create IN_PERSON or BOTH without addressId and locationAddress is 422 BIZ-010")
    void createPhysicalSlotWithoutAnyAddressIsRejected() {
        BusinessRuleViolationException inPerson = assertThrows(BusinessRuleViolationException.class,
                () -> createSlot(SlotSessionType.IN_PERSON, "   ", null));
        BusinessRuleViolationException both = assertThrows(BusinessRuleViolationException.class,
                () -> createSlot(SlotSessionType.BOTH, null, null));

        assertEquals("BIZ-010", inPerson.getCode());
        assertEquals("BIZ-010", both.getCode());
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("create VIRTUAL with addressId is 422 BIZ-010")
    void createVirtualSlotWithAddressIsRejected() {
        BusinessRuleViolationException failure = assertThrows(BusinessRuleViolationException.class,
                () -> createSlot(SlotSessionType.VIRTUAL, null, null, 77L));

        assertEquals("BIZ-010", failure.getCode());
        verify(addressRepository, never()).findByIdAndDoctorId(any(), any());
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("bulk create with addressId links every generated slot and snapshots once")
    void bulkCreateWithAddressIdLinksEverySlot() {
        Address saved = savedAddress(77L);
        when(addressRepository.findByIdAndDoctorId(77L, DOCTOR_ID))
                .thenReturn(Optional.of(saved));

        List<AvailabilitySlot> created = bulkCreate(SlotSessionType.IN_PERSON, null, null, 77L);

        assertEquals(2, created.size());
        assertTrue(created.stream().allMatch(slot -> slot.getAddress() == saved));
        assertTrue(created.stream()
                .allMatch(slot -> "ونک, خیابان ولیعصر".equals(slot.getLocationAddress())));
        verify(addressRepository, times(1)).findByIdAndDoctorId(77L, DOCTOR_ID);
    }

    @Test
    @DisplayName("update with addressId refreshes the locationAddress snapshot and link")
    void updateWithAddressIdRefreshesSnapshot() {
        AvailabilitySlot slot = stubUpdateSlot(5L, null);
        slot.setSessionType(SlotSessionType.IN_PERSON);
        slot.setLocationAddress("Old clinic");
        Address saved = savedAddress(77L);
        when(addressRepository.findByIdAndDoctorId(77L, DOCTOR_ID))
                .thenReturn(Optional.of(saved));

        DoctorSlotResponse response = slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(null, null, null, 77L, null, null, null));

        assertEquals("ونک, خیابان ولیعصر", response.locationAddress());
        assertSame(saved, slot.getAddress());
        assertEquals("ونک, خیابان ولیعصر", slot.getLocationAddress());
    }

    @Test
    @DisplayName("update to VIRTUAL clears the address link and the snapshot")
    void updateToVirtualClearsAddress() {
        AvailabilitySlot slot = stubUpdateSlot(5L, null);
        slot.setSessionType(SlotSessionType.IN_PERSON);
        slot.setLocationAddress("Old clinic");
        slot.setAddress(savedAddress(77L));

        DoctorSlotResponse response = slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(null, null, SlotSessionType.VIRTUAL, null, null, null, null));

        assertNull(slot.getAddress());
        assertNull(slot.getLocationAddress());
        assertNull(response.locationAddress());
        assertEquals(SlotSessionType.VIRTUAL, response.sessionType());
    }

    @Test
    @DisplayName("update to VIRTUAL together with addressId is rejected with 422 BIZ-010")
    void updateToVirtualWithAddressIsRejected() {
        AvailabilitySlot slot = TestFixtures.slot(5L, doctor);
        slot.setSessionType(SlotSessionType.IN_PERSON);
        slot.setLocationAddress("Old clinic");
        when(slotRepository.findByIdAndDoctorUserIdForUpdate(5L, DOCTOR_USER_ID))
                .thenReturn(Optional.of(slot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any()))
                .thenReturn(false);

        BusinessRuleViolationException failure = assertThrows(BusinessRuleViolationException.class,
                () -> slotService.update(DOCTOR_USER_ID, 5L,
                        new UpdateSlotRequest(null, null, SlotSessionType.VIRTUAL, 77L, null, null,
                                null)));

        assertEquals("BIZ-010", failure.getCode());
        verify(addressRepository, never()).findByIdAndDoctorId(any(), any());
        verify(slotRepository, never()).save(slot);
    }

    @Test
    @DisplayName("update with only legacy locationAddress keeps the free text and link state")
    void updateWithLegacyLocationAddressUnchanged() {
        AvailabilitySlot slot = stubUpdateSlot(5L, null);
        slot.setSessionType(SlotSessionType.IN_PERSON);
        slot.setLocationAddress("Old clinic");

        DoctorSlotResponse response = slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(null, null, null, null, "New clinic", null, null));

        assertEquals("New clinic", response.locationAddress());
        assertEquals("New clinic", slot.getLocationAddress());
        assertNull(slot.getAddress());
    }

    // ------------------------------------------------------------------ helpers

    private Address savedAddress(long id) {
        Address address = new Address(null, "ونک", "خیابان ولیعصر", null, null, null);
        TestFixtures.setField(address, "id", id);
        address.setDoctor(doctor);
        address.setPrimary(true);
        return address;
    }

    private void enableJaas() {
        jaasProperties.setEnabled(true);
    }

    private void enableSelfHosted() {
        selfHostedProperties.setEnabled(true);
        selfHostedProperties.setDomain(DOMAIN);
        selfHostedProperties.setAppId("hamyar");
        selfHostedProperties.setAppSecret(SECRET);
    }

    private DoctorSlotResponse createSlot(SlotSessionType type, String address, String meetingUrl) {
        return createSlot(type, address, meetingUrl, null);
    }

    private DoctorSlotResponse createSlot(SlotSessionType type, String address, String meetingUrl,
                                          Long addressId) {
        Instant start = TestFixtures.NOW.plusSeconds(7 * 86400);
        Instant end = start.plusSeconds(1800);
        when(doctorRepository.findByUserId(DOCTOR_USER_ID)).thenReturn(Optional.of(doctor));
        when(slotRepository.existsOpenOverlapping(eq(DOCTOR_ID), eq(start), eq(end)))
                .thenReturn(false);
        return slotService.create(DOCTOR_USER_ID,
                new CreateSlotRequest(start, end, type, addressId, address, meetingUrl));
    }

    private List<AvailabilitySlot> bulkCreate(SlotSessionType type, String address,
                                              String meetingUrl) {
        return bulkCreate(type, address, meetingUrl, null);
    }

    @SuppressWarnings("unchecked")
    private List<AvailabilitySlot> bulkCreate(SlotSessionType type, String address,
                                              String meetingUrl, Long addressId) {
        LocalDate from = LocalDate.ofInstant(TestFixtures.NOW, ZoneOffset.UTC).plusWeeks(1);
        LocalDate to = from.plusWeeks(1);
        WeekDay day = WeekDay.valueOf(from.getDayOfWeek().name().substring(0, 3));
        when(doctorRepository.findByUserId(DOCTOR_USER_ID)).thenReturn(Optional.of(doctor));
        when(slotRepository.findOverlapping(eq(DOCTOR_ID), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of());
        BulkCreateSlotsResponse response = slotService.bulkCreate(DOCTOR_USER_ID,
                new BulkCreateSlotsRequest(day, LocalTime.of(10, 0), LocalTime.of(11, 0),
                        type, addressId, address, meetingUrl, from, to));
        ArgumentCaptor<List<AvailabilitySlot>> captor = ArgumentCaptor.forClass(List.class);
        verify(slotRepository).saveAll(captor.capture());
        assertEquals(2, response.createdCount());
        assertEquals(2, captor.getValue().size());
        return captor.getValue();
    }

    private AvailabilitySlot stubUpdateSlot(long slotId, String meetingUrl) {
        AvailabilitySlot slot = TestFixtures.slot(slotId, doctor);
        slot.setMeetingUrl(meetingUrl);
        slot.setOpen(true);
        when(slotRepository.findByIdAndDoctorUserIdForUpdate(slotId, DOCTOR_USER_ID))
                .thenReturn(Optional.of(slot));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(slotId), anyList(), any()))
                .thenReturn(false);
        when(slotRepository.findOverlapping(eq(DOCTOR_ID), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(slot));
        return slot;
    }

    @Test
    @DisplayName("weekly bulk creation matches the abbreviated WeekDay value")
    void weeklyBulkCreationMatchesAbbreviatedWeekday() {
        LocalDate from = LocalDate.ofInstant(TestFixtures.NOW, ZoneOffset.UTC).plusWeeks(1);
        LocalDate to = from.plusWeeks(1);
        WeekDay day = WeekDay.valueOf(from.getDayOfWeek().name().substring(0, 3));
        when(doctorRepository.findByUserId(DOCTOR_USER_ID)).thenReturn(Optional.of(doctor));
        when(slotRepository.findOverlapping(eq(20L), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of());

        BulkCreateSlotsResponse response = slotService.bulkCreate(DOCTOR_USER_ID,
                new BulkCreateSlotsRequest(day, LocalTime.of(10, 0), LocalTime.of(11, 0),
                        SlotSessionType.IN_PERSON, null, "Clinic address", null, from, to));

        assertEquals(2, response.createdCount());
        verify(slotRepository).saveAll(anyList());
    }

    private AvailabilitySlot slotAt(long id, Instant startAt, boolean open) {
        AvailabilitySlot slot = TestFixtures.slot(id, doctor);
        slot.setStartAt(startAt);
        slot.setEndAt(startAt.plusSeconds(1800));
        slot.setOpen(open);
        return slot;
    }
}
