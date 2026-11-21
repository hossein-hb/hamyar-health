package ir.ArkByte.hamyar.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.reminder.api.dto.CreateReminderRequest;
import ir.ArkByte.hamyar.reminder.api.dto.DraftReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderOccurrenceResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ScheduleResponse;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateDraftRequest;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateReminderRequest;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderSource;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.reminder.mapper.ReminderMapper;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

class ReminderMapperTest {

    private final ReminderMapper mapper = new ReminderMapper();
    private final User user = TestFixtures.user(42L, RoleName.ELDERLY);

    @Test
    void responseIsFullyPopulatedAndComputesOverdue() {
        Reminder reminder = TestFixtures.reminder(11L, user);

        ReminderResponse future = mapper.toResponse(reminder, TestFixtures.NOW);
        assertFalse(future.overdue());
        assertNotNull(future.createdAt());
        assertNotNull(future.updatedAt());

        reminder.setRemindAt(TestFixtures.NOW.minusSeconds(60));
        ReminderResponse past = mapper.toResponse(reminder, TestFixtures.NOW);
        assertTrue(past.overdue());

        reminder.setStatus(ReminderStatus.COMPLETED);
        assertFalse(mapper.toResponse(reminder, TestFixtures.NOW).overdue());
        TestFixtures.assertNoForbiddenComponents(future);
    }

    @Test
    void newReminderFillsEveryMandatoryField() {
        CreateReminderRequest request = new CreateReminderRequest("قرص فشار خون", "بعد از صبحانه",
                TestFixtures.NOW.plusSeconds(3600), ReminderType.MEDICATION, null, true);

        Reminder reminder = mapper.toNewReminder(request, user);

        assertSame(user, reminder.getUser());
        assertEquals("قرص فشار خون", reminder.getTitle());
        assertEquals(ReminderType.MEDICATION, reminder.getReminderType());
        assertEquals(request.remindAt(), reminder.getRemindAt());
        assertEquals(ReminderSource.USER, reminder.getSource());
        assertEquals(ReminderStatus.CONFIRMED, reminder.getStatus());
        assertTrue(reminder.isNotifyFamily());
    }

    @Test
    void applyUpdateReplacesEveryEditableField() {
        Reminder reminder = TestFixtures.reminder(11L, user);
        Instant newTime = TestFixtures.NOW.plusSeconds(7200);

        mapper.applyUpdate(reminder, new UpdateReminderRequest("عنوان تازه", "شرح تازه", newTime,
                ReminderType.DAILY, null, false));

        assertEquals("عنوان تازه", reminder.getTitle());
        assertEquals("شرح تازه", reminder.getDescription());
        assertEquals(newTime, reminder.getRemindAt());
        assertEquals(ReminderType.DAILY, reminder.getReminderType());
        assertFalse(reminder.isNotifyFamily());
        assertEquals(ReminderStatus.CONFIRMED, reminder.getStatus());
    }

    @Test
    void draftResponseExposesOriginalTextAndNeedsConfirmation() {
        Reminder reminder = TestFixtures.reminder(41L, user);
        reminder.setStatus(ReminderStatus.DRAFT);
        reminder.setSource(ReminderSource.AI_PARSED);

        DraftReminderResponse response = mapper.toDraftResponse(reminder, TestFixtures.NOW);

        assertEquals("فردا صبح قرص بخورم", response.originalText());
        assertTrue(response.needsConfirmation());
        assertEquals(ReminderSource.AI_PARSED, response.source());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void applyDraftUpdateLeavesNullComponentsUnchanged() {
        Reminder reminder = TestFixtures.reminder(41L, user);
        reminder.setStatus(ReminderStatus.DRAFT);
        String title = reminder.getTitle();
        Instant remindAt = reminder.getRemindAt();

        mapper.applyDraftUpdate(reminder, new UpdateDraftRequest(null, null, null, null, null));

        assertEquals(title, reminder.getTitle());
        assertEquals(remindAt, reminder.getRemindAt());
        assertEquals(ReminderType.MEDICATION, reminder.getReminderType());
    }

    @Test
    void applyDraftUpdateChangesOnlySuppliedComponents() {
        Reminder reminder = TestFixtures.reminder(41L, user);
        reminder.setStatus(ReminderStatus.DRAFT);
        Instant newTime = TestFixtures.NOW.plusSeconds(10000);

        mapper.applyDraftUpdate(reminder, new UpdateDraftRequest("عنوان", newTime,
                ReminderType.APPOINTMENT, null, false));

        assertEquals("عنوان", reminder.getTitle());
        assertEquals(newTime, reminder.getRemindAt());
        assertEquals(ReminderType.APPOINTMENT, reminder.getReminderType());
        assertFalse(reminder.isNotifyFamily());
    }

    @Test
    void occurrenceUsesTheComputedTimeForOverdue() {
        Reminder reminder = TestFixtures.reminder(11L, user);

        ReminderOccurrenceResponse response = mapper.toOccurrence(reminder,
                TestFixtures.NOW.minusSeconds(600), TestFixtures.NOW);

        assertEquals(11L, response.reminderId());
        assertEquals(TestFixtures.NOW.minusSeconds(600), response.time());
        assertTrue(response.overdue());
        TestFixtures.assertNoForbiddenComponents(response);
    }

    @Test
    void scheduleCombinesTheSuppliedLists() {
        ReminderOccurrenceResponse occurrence = mapper.toOccurrence(
                TestFixtures.reminder(11L, user), TestFixtures.NOW, TestFixtures.NOW);
        LocalDate date = LocalDate.of(2026, 11, 9);

        ScheduleResponse schedule = mapper.toSchedule(date, List.of(occurrence), List.of());

        assertEquals(date, schedule.date());
        assertEquals(1, schedule.reminders().size());
        assertEquals(0, schedule.appointments().size());
        TestFixtures.assertNoForbiddenComponents(schedule);
    }

    @Test
    void voiceDraftPairsTheTranscriptWithTheDraft() {
        Reminder reminder = TestFixtures.reminder(41L, user);
        reminder.setStatus(ReminderStatus.DRAFT);

        var response = mapper.toVoiceDraft("فردا صبح قرص بخورم", reminder, TestFixtures.NOW);

        assertEquals("فردا صبح قرص بخورم", response.transcript());
        assertEquals(41L, response.draft().id());
    }

    @Test
    void mapperHoldsNoPersistenceInfrastructure() {
        TestFixtures.assertNoPersistenceFields(ReminderMapper.class);
    }
}
