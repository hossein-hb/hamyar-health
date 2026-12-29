package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.doctor.api.dto.BulkCreateSlotsRequest;
import ir.ArkByte.hamyar.doctor.api.dto.BulkCreateSlotsResponse;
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
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.video.config.JaasProperties;

/** Overlap rules of slot editing and the truthfulness of next-available (API 3.4.5, 3.4.12). */
@ExtendWith(MockitoExtension.class)
class AvailabilitySlotServiceTest {

    private static final long DOCTOR_USER_ID = 20L;

    @Mock private AvailabilitySlotRepository slotRepository;
    @Mock private DoctorRepository doctorRepository;
    @Mock private AppointmentRepository appointmentRepository;

    private AvailabilitySlotService slotService;
    private Doctor doctor;

    @BeforeEach
    void setUp() {
        slotService = new AvailabilitySlotService(slotRepository, doctorRepository,
                appointmentRepository, new DoctorMapper(),
                new MeetingUrlGenerator(new JaasProperties()),
                Clock.fixed(TestFixtures.NOW, ZoneOffset.UTC), ZoneOffset.UTC);

        User doctorUser = TestFixtures.user(DOCTOR_USER_ID, RoleName.DOCTOR);
        doctor = TestFixtures.doctor(20L, doctorUser, TestFixtures.specialty(3, "Cardiology"));
        doctor.setVerificationStatus(DoctorVerificationStatus.VERIFIED);
        lenient().when(slotRepository.save(any(AvailabilitySlot.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("editing a slot onto another open slot is a 409 BIZ-003 overlap")
    void updateRejectsOverlapWithAnotherOpenSlot() {
        AvailabilitySlot mine = TestFixtures.slot(5L, doctor);
        mine.setStartAt(TestFixtures.NOW.plusSeconds(10 * 86400));
        mine.setEndAt(TestFixtures.NOW.plusSeconds(10 * 86400 + 1800));
        AvailabilitySlot other = TestFixtures.slot(6L, doctor);

        when(slotRepository.findByIdAndDoctorUserId(5L, DOCTOR_USER_ID)).thenReturn(Optional.of(mine));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(false);
        when(slotRepository.findOverlapping(eq(20L), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(mine, other));

        assertThrows(ConflictException.class, () -> slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(other.getStartAt(), other.getEndAt(), null, null, null, null)));
    }

    @Test
    @DisplayName("editing a slot that only overlaps itself is allowed")
    void updateIgnoresTheSlotItself() {
        AvailabilitySlot mine = TestFixtures.slot(5L, doctor);
        when(slotRepository.findByIdAndDoctorUserId(5L, DOCTOR_USER_ID)).thenReturn(Optional.of(mine));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(false);
        when(slotRepository.findOverlapping(eq(20L), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(mine));

        assertEquals(5L, slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(null, null, null, null, null, null)).id().longValue());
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
        when(slotRepository.findAll(any(Specification.class), any(Sort.class)))
                .thenReturn(List.of(past, free, booked, closed));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(false);
        when(appointmentRepository.existsActiveBySlotIdAt(eq(6L), anyList(), any())).thenReturn(true);
        when(appointmentRepository.existsActiveBySlotIdAt(eq(7L), anyList(), any())).thenReturn(false);

        List<SlotResponse> slots = slotService.listPublicSlots(20L, null, true);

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
        when(slotRepository.findByIdAndDoctorUserId(5L, DOCTOR_USER_ID)).thenReturn(Optional.of(mine));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(false);
        when(slotRepository.findOverlapping(eq(20L), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(mine));

        slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(TestFixtures.NOW.plusSeconds(5 * 86400),
                        TestFixtures.NOW.plusSeconds(5 * 86400 + 1800), null, null, null, null));

        verify(appointmentRepository).expireDueForSlot(5L, TestFixtures.NOW);
        verify(appointmentRepository).existsActiveBySlotIdAt(eq(5L), anyList(), eq(TestFixtures.NOW));
    }

    @Test
    @DisplayName("a doctor cannot structurally edit a slot with an open unpaid hold")
    void updateRejectsSlotWithOpenHold() {
        AvailabilitySlot mine = TestFixtures.slot(5L, doctor);
        when(slotRepository.findByIdAndDoctorUserId(5L, DOCTOR_USER_ID)).thenReturn(Optional.of(mine));
        when(appointmentRepository.existsActiveBySlotIdAt(eq(5L), anyList(), any())).thenReturn(true);

        assertThrows(ConflictException.class, () -> slotService.update(DOCTOR_USER_ID, 5L,
                new UpdateSlotRequest(TestFixtures.NOW.plusSeconds(5 * 86400),
                        TestFixtures.NOW.plusSeconds(5 * 86400 + 1800), null, null, null, null)));
        verify(appointmentRepository).expireDueForSlot(5L, TestFixtures.NOW);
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

        verify(appointmentRepository).expireDueForSlot(5L, TestFixtures.NOW);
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
                        SlotSessionType.IN_PERSON, "Clinic address", null, from, to));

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
