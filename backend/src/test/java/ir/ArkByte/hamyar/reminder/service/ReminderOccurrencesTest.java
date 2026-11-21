package ir.ArkByte.hamyar.reminder.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.RepeatRule;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;

/** Expansion of the single-row repeating reminder model (phase 6). */
class ReminderOccurrencesTest {

    private static final ZoneId TEHRAN = ZoneId.of("Asia/Tehran");

    @Test
    @DisplayName("a one-off reminder appears only inside its own day")
    void oneOffReminderIsSingle() {
        Reminder reminder = TestFixtures.reminder(1L, TestFixtures.user(1L, RoleName.ELDERLY));
        LocalDate day = LocalDate.of(2026, 11, 9); // the fixture's own day, in Tehran
        Instant dayStart = day.atStartOfDay(TEHRAN).toInstant();
        Instant dayEnd = day.plusDays(1).atStartOfDay(TEHRAN).toInstant();

        assertEquals(List.of(reminder.getRemindAt()),
                ReminderOccurrences.within(reminder, dayStart, dayEnd, TEHRAN));
        assertEquals(List.of(), ReminderOccurrences.within(reminder, dayStart.plusSeconds(86_400),
                dayEnd.plusSeconds(86_400), TEHRAN));
    }

    @Test
    @DisplayName("a daily reminder expands once per day, at the same local time")
    void dailyReminderExpandsPerDay() {
        Reminder reminder = daily(Instant.parse("2026-11-10T04:30:00Z")); // 08:00 Tehran
        LocalDate day = LocalDate.of(2026, 11, 20);
        Instant dayStart = day.atStartOfDay(TEHRAN).toInstant();
        Instant dayEnd = day.plusDays(1).atStartOfDay(TEHRAN).toInstant();

        List<Instant> occurrences = ReminderOccurrences.within(reminder, dayStart, dayEnd, TEHRAN);

        assertEquals(List.of(Instant.parse("2026-11-20T04:30:00Z")), occurrences);
    }

    @Test
    @DisplayName("the next occurrence is always in the future, even when completing early")
    void nextOccurrenceMovesPastNow() {
        Reminder reminder = daily(Instant.parse("2026-11-10T04:30:00Z"));

        Instant next = ReminderOccurrences.next(reminder, Instant.parse("2026-11-20T04:31:00Z"),
                TEHRAN);

        assertEquals(Instant.parse("2026-11-21T04:30:00Z"), next);
    }

    @Test
    @DisplayName("a monthly reminder keeps its local time across a short month")
    void monthlyReminderAdvancesInLocalTime() {
        Reminder reminder = TestFixtures.reminder(2L, TestFixtures.user(2L, RoleName.ELDERLY));
        reminder.setRemindAt(Instant.parse("2026-01-30T06:30:00Z")); // 10:00 Tehran
        reminder.setRepeatRule(RepeatRule.MONTHLY);

        Instant next = ReminderOccurrences.next(reminder, Instant.parse("2026-02-01T00:00:00Z"),
                TEHRAN);

        // 30 January + 1 month has no 30 February, so Java keeps the last valid day of the month.
        assertEquals(Instant.parse("2026-02-28T06:30:00Z"), next);
    }

    @Test
    @DisplayName("the instant order is preserved and nothing is duplicated")
    void occurrencesAreAscendingAndUnique() {
        Reminder reminder = daily(Instant.parse("2026-11-10T04:30:00Z"));
        Instant dayStart = LocalDate.of(2026, 11, 18).atStartOfDay(TEHRAN).toInstant();
        Instant dayEnd = LocalDate.of(2026, 11, 25).atStartOfDay(TEHRAN).toInstant();

        List<Instant> occurrences = ReminderOccurrences.within(reminder, dayStart, dayEnd, TEHRAN);

        assertEquals(7, occurrences.size());
        for (int index = 1; index < occurrences.size(); index++) {
            assertTrue(occurrences.get(index).isAfter(occurrences.get(index - 1)));
        }
    }

    @Test
    @DisplayName("a reminder without a time produces no occurrence")
    void missingTimeProducesNothing() {
        Reminder reminder = TestFixtures.reminder(3L, TestFixtures.user(3L, RoleName.ELDERLY));
        reminder.setRemindAt(null);

        assertTrue(ReminderOccurrences.within(reminder, Instant.EPOCH, Instant.EPOCH.plusSeconds(86_400),
                TEHRAN).isEmpty());
    }

    private static Reminder daily(Instant remindAt) {
        Reminder reminder = TestFixtures.reminder(9L, TestFixtures.user(9L, RoleName.ELDERLY));
        reminder.setRemindAt(remindAt);
        reminder.setRepeatRule(RepeatRule.DAILY);
        return reminder;
    }
}
