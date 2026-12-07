package ir.ArkByte.hamyar.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderOccurrenceResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ScheduleResponse;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.reminder.mapper.ReminderMapper;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

class ReminderMapperTest {

    private static final int DEFAULT_LEAD_TIME = 60;

    private final ReminderMapper mapper = new ReminderMapper();
    private final User user = TestFixtures.user(42L, RoleName.PATIENT);

    @Test
    void responseIsFullyPopulatedAndComputesOverdue() {
        Reminder reminder = appointmentReminder();

        ReminderResponse future = mapper.toResponse(reminder, TestFixtures.NOW, DEFAULT_LEAD_TIME);
        assertFalse(future.overdue());
        assertNotNull(future.createdAt());
        assertNotNull(future.updatedAt());

        reminder.setRemindAt(TestFixtures.NOW.minusSeconds(60));
        ReminderResponse past = mapper.toResponse(reminder, TestFixtures.NOW, DEFAULT_LEAD_TIME);
        assertTrue(past.overdue());

        reminder.setStatus(ReminderStatus.COMPLETED);
        assertFalse(mapper.toResponse(reminder, TestFixtures.NOW, DEFAULT_LEAD_TIME).overdue());
        TestFixtures.assertNoForbiddenComponents(future);
    }

    @Test
    void responseExposesTheAppointmentAndTheEffectiveLeadTime() {
        Reminder reminder = appointmentReminder();

        ReminderResponse followingThePreference =
                mapper.toResponse(reminder, TestFixtures.NOW, DEFAULT_LEAD_TIME);
        assertEquals(501L, followingThePreference.appointmentId());
        assertEquals(reminder.getAppointment().getStartAt(), followingThePreference.appointmentStartAt());
        assertEquals(DEFAULT_LEAD_TIME, followingThePreference.leadTimeMinutes());
        assertFalse(followingThePreference.leadTimeCustomized());
        assertTrue(followingThePreference.active());
        assertEquals(1, followingThePreference.remindBeforeHours());
        assertEquals(0, followingThePreference.remindBeforeMinutes());

        reminder.setLeadTimeMinutes(80);
        ReminderResponse customized = mapper.toResponse(reminder, TestFixtures.NOW, DEFAULT_LEAD_TIME);
        assertEquals(80, customized.leadTimeMinutes());
        assertTrue(customized.leadTimeCustomized());
        assertEquals(1, customized.remindBeforeHours());
        assertEquals(20, customized.remindBeforeMinutes());

        reminder.setActive(false);
        assertFalse(mapper.toResponse(reminder, TestFixtures.NOW, DEFAULT_LEAD_TIME).active());
    }

    @Test
    void occurrenceUsesTheComputedTimeForOverdue() {
        Reminder reminder = appointmentReminder();

        ReminderOccurrenceResponse response = mapper.toOccurrence(reminder,
                TestFixtures.NOW.minusSeconds(600), TestFixtures.NOW, DEFAULT_LEAD_TIME);

        assertEquals(11L, response.reminderId());
        assertEquals(TestFixtures.NOW.minusSeconds(600), response.time());
        assertTrue(response.overdue());
        assertEquals(reminder.getAppointment().getStartAt(), response.appointmentStartAt());
        assertEquals(DEFAULT_LEAD_TIME, response.leadTimeMinutes());
        assertFalse(response.leadTimeCustomized());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void occurrenceCarriesACustomLeadTime() {
        Reminder reminder = appointmentReminder();
        reminder.setLeadTimeMinutes(15);

        ReminderOccurrenceResponse response = mapper.toOccurrence(reminder,
                reminder.getRemindAt(), TestFixtures.NOW, DEFAULT_LEAD_TIME);

        assertEquals(15, response.leadTimeMinutes());
        assertTrue(response.leadTimeCustomized());
        assertEquals(ReminderType.APPOINTMENT, response.type());
    }

    @Test
    void aReminderWithoutAnAppointmentStillMaps() {
        Reminder reminder = TestFixtures.reminder(11L, user);

        ReminderResponse response = mapper.toResponse(reminder, TestFixtures.NOW, DEFAULT_LEAD_TIME);

        assertNull(response.appointmentId());
        assertNull(response.appointmentStartAt());
        assertEquals(DEFAULT_LEAD_TIME, response.leadTimeMinutes());
    }

    @Test
    void scheduleCombinesTheSuppliedLists() {
        ReminderOccurrenceResponse occurrence = mapper.toOccurrence(appointmentReminder(),
                TestFixtures.NOW, TestFixtures.NOW, DEFAULT_LEAD_TIME);
        LocalDate date = LocalDate.of(2026, 11, 9);

        ScheduleResponse schedule = mapper.toSchedule(date, List.of(occurrence), List.of());

        assertEquals(date, schedule.date());
        assertEquals(1, schedule.reminders().size());
        assertEquals(0, schedule.appointments().size());
        TestFixtures.assertNoForbiddenComponents(schedule);
    }

    @Test
    void mapperHoldsNoPersistenceInfrastructure() {
        TestFixtures.assertNoPersistenceFields(ReminderMapper.class);
    }

    private Reminder appointmentReminder() {
        User doctorUser = TestFixtures.user(20L, RoleName.DOCTOR);
        Doctor doctor = TestFixtures.doctor(20L, doctorUser, TestFixtures.specialty(3, "Cardiology"));
        AvailabilitySlot slot = TestFixtures.slot(5L, doctor);
        Appointment appointment = TestFixtures.appointment(501L, user, doctor, slot, null);

        Reminder reminder = TestFixtures.reminder(11L, user);
        reminder.setAppointment(appointment);
        reminder.setRemindAt(appointment.getStartAt().minus(Duration.ofMinutes(DEFAULT_LEAD_TIME)));
        return reminder;
    }
}
