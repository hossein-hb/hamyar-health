package ir.ArkByte.hamyar.reminder.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.common.integration.GroqClient;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.reminder.domain.RepeatRule;
import ir.ArkByte.hamyar.reminder.service.ReminderTextParser.ParsedReminder;
import tools.jackson.databind.json.JsonMapper;

class LlmReminderTextParserTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Tehran");
    /** Friday 2026-11-20 10:00 Tehran. */
    private static final Instant NOW = ZonedDateTime.of(2026, 11, 20, 10, 0, 0, 0, ZONE).toInstant();

    /** Stub: no network; returns a canned model answer or throws. */
    private static final class StubGroq extends GroqClient {
        private final boolean configured;
        private final String answer;

        StubGroq(boolean configured, String answer) {
            super(JsonMapper.builder().build(), "", "m", "w");
            this.configured = configured;
            this.answer = answer;
        }

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public String chatJson(String system, String user) {
            if (answer == null) {
                throw new IllegalStateException("network down");
            }
            return answer;
        }
    }

    private LlmReminderTextParser parser(boolean configured, String answer) {
        return new LlmReminderTextParser(new StubGroq(configured, answer),
                new RuleBasedReminderParser(), JsonMapper.builder().build());
    }

    @Test
    void usesModelAnswer() {
        String json = "{\"title\":\"قرص فشار\",\"date\":\"2026-11-21\",\"time\":\"08:00\","
                + "\"repeat\":null,\"type\":\"MEDICATION\"}";
        ParsedReminder p = parser(true, json).parse("فردا ساعت ۸ صبح قرص فشارم رو یادم بنداز", NOW, ZONE);
        assertEquals("قرص فشار", p.title());
        assertEquals(ZonedDateTime.of(2026, 11, 21, 8, 0, 0, 0, ZONE).toInstant(), p.remindAt());
        assertEquals(ReminderType.MEDICATION, p.type());
        assertNull(p.repeatRule());
    }

    @Test
    void acceptsFencedJsonAndRepeat() {
        String json = "```json\n{\"title\":\"قرص قند\",\"date\":null,\"time\":\"21:00\","
                + "\"repeat\":\"DAILY\",\"type\":\"OTHER\"}\n```";
        ParsedReminder p = parser(true, json).parse("هر روز ساعت ۹ شب قرص قند", NOW, ZONE);
        assertEquals(RepeatRule.DAILY, p.repeatRule());
        assertEquals(ZonedDateTime.of(2026, 11, 20, 21, 0, 0, 0, ZONE).toInstant(), p.remindAt());
    }

    @Test
    void missingTimeGivesNullRemindAt() {
        String json = "{\"title\":\"دکتر چشم\",\"date\":\"2026-11-21\",\"time\":null,"
                + "\"repeat\":null,\"type\":\"APPOINTMENT\"}";
        assertNull(parser(true, json).parse("فردا دکتر چشم", NOW, ZONE).remindAt());
    }

    @Test
    void invalidModelAnswerFallsBackToRules() {
        ParsedReminder p = parser(true, "not json").parse("فردا ساعت 8 صبح قرص", NOW, ZONE);
        assertEquals(ZonedDateTime.of(2026, 11, 21, 8, 0, 0, 0, ZONE).toInstant(), p.remindAt());
    }

    @Test
    void networkFailureFallsBackToRules() {
        ParsedReminder p = parser(true, null).parse("فردا ساعت 8 صبح قرص", NOW, ZONE);
        assertEquals(ReminderType.MEDICATION, p.type());
    }

    @Test
    void notConfiguredUsesRulesWithoutCallingModel() {
        ParsedReminder p = parser(false, "{\"title\":\"x\"}").parse("فردا ساعت 8 صبح قرص", NOW, ZONE);
        assertEquals(ReminderType.MEDICATION, p.type());
    }

    @Test
    void contractViolationIsRejected() {
        LlmReminderTextParser lp = parser(true, "");
        assertThrows(RuntimeException.class,
                () -> lp.fromModelJson("{\"title\":\"x\",\"time\":\"25:99\"}", "x", NOW, ZONE));
        assertThrows(RuntimeException.class,
                () -> lp.fromModelJson("{\"title\":\"x\",\"repeat\":\"YEARLY\"}", "x", NOW, ZONE));
        assertThrows(RuntimeException.class,
                () -> lp.fromModelJson("{\"title\":\"  \"}", "x", NOW, ZONE));
    }
}
