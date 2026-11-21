package ir.ArkByte.hamyar.reminder.service;

import java.time.Instant;
import java.time.ZoneId;

import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.reminder.domain.RepeatRule;

/**
 * Port that turns one natural-language request into the fields of a reminder draft (Sprint 3:
 * 3.2.1/3.2.2, FR-02).
 *
 * <p>The MVP has no language-model provider, so the only implementation in the project is the
 * rule-based fallback {@link RuleBasedReminderParser}. A production LLM adapter would implement
 * this interface and would set {@code AssessmentEngine.LLM} equivalent provenance on the draft;
 * the service depends on the port only, so swapping it in needs no change here.</p>
 */
public interface ReminderTextParser {

    /**
     * Parses one request.
     *
     * @param text the user's sentence
     * @param now  the reference instant
     * @param zone the user-facing zone used to interpret "tomorrow" and "08:00"
     * @return the parsed draft fields; {@code remindAt} is null when no time could be understood
     */
    ParsedReminder parse(String text, Instant now, ZoneId zone);

    /** Parsed fields of a draft; the service persists them into a {@code DRAFT} reminder row. */
    record ParsedReminder(String title, Instant remindAt, ReminderType type, RepeatRule repeatRule) {
    }
}
