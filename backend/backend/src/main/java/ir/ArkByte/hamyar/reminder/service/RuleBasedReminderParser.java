package ir.ArkByte.hamyar.reminder.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.reminder.domain.RepeatRule;

/**
 * Rule-based fallback parser for reminder requests (FR-02).
 *
 * <p>It implements the documented fallback of the proposal: when no language model is available
 * the request is parsed with keyword and time-pattern rules instead of failing. The rules are
 * intentionally small and predictable, and the produced draft is never confirmed automatically
 * (the safety rule of API v2).</p>
 */
@Component
public class RuleBasedReminderParser implements ReminderTextParser {

    /** {@code ساعت ۸} or {@code ساعت 08:30}. */
    private static final Pattern TIME = Pattern.compile("ساعت\\s*(\\d{1,2})(?::(\\d{1,2}))?");

    private static final int MAX_TITLE_LENGTH = 150;
    private static final String DEFAULT_TITLE = "یادآور";

    @Override
    public ParsedReminder parse(String text, Instant now, ZoneId zone) {
        String normalized = normalizeDigits(text == null ? "" : text).trim();
        ReminderType type = detectType(normalized);
        RepeatRule repeatRule = detectRepeat(normalized);
        Instant remindAt = detectTime(normalized, now, zone);
        return new ParsedReminder(title(normalized), remindAt, type, repeatRule);
    }

    private static ReminderType detectType(String text) {
        if (containsAny(text, "دارو", "قرص", "شربت", "تزریق", "انسولین", "ویتامین")) {
            return ReminderType.MEDICATION;
        }
        if (containsAny(text, "نوبت", "ویزیت", "دکتر", "پزشک")) {
            return ReminderType.APPOINTMENT;
        }
        if (containsAny(text, "ورزش", "پیاده‌روی", "آب خوردن", "قدم")) {
            return ReminderType.DAILY;
        }
        return ReminderType.OTHER;
    }

    private static RepeatRule detectRepeat(String text) {
        if (containsAny(text, "هر روز", "روزانه", "هرروز")) {
            return RepeatRule.DAILY;
        }
        if (containsAny(text, "هر هفته", "هفتگی", "هرهفته")) {
            return RepeatRule.WEEKLY;
        }
        if (containsAny(text, "هر ماه", "ماهانه", "هرماه")) {
            return RepeatRule.MONTHLY;
        }
        return null;
    }

    /** Resolves "tomorrow at 08:00" into the next future occurrence; null when no time is stated. */
    private static Instant detectTime(String text, Instant now, ZoneId zone) {
        Matcher matcher = TIME.matcher(text);
        if (!matcher.find()) {
            return null;
        }
        int hour = Integer.parseInt(matcher.group(1));
        int minute = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2));
        if (hour > 23 || minute > 59) {
            return null;
        }
        if (hour < 12 && containsAny(text, "عصر", "بعد از ظهر", "بعدازظهر", "شب")) {
            hour += 12;
        } else if (hour == 12 && containsAny(text, "صبح")) {
            hour = 0;
        }

        LocalDate day = resolveDay(text, now, zone);
        ZonedDateTime candidate = ZonedDateTime.of(day, LocalTime.of(hour, minute), zone);
        if (!candidate.toInstant().isAfter(now)) {
            candidate = candidate.plusDays(1);
        }
        return candidate.toInstant();
    }

    private static LocalDate resolveDay(String text, Instant now, ZoneId zone) {
        LocalDate today = now.atZone(zone).toLocalDate();
        if (containsAny(text, "پس‌فردا", "پس فردا", "پسفردا")) {
            return today.plusDays(2);
        }
        if (containsAny(text, "فردا")) {
            return today.plusDays(1);
        }
        return today;
    }

    private static String title(String text) {
        if (text.isBlank()) {
            return DEFAULT_TITLE;
        }
        return text.length() <= MAX_TITLE_LENGTH ? text : text.substring(0, MAX_TITLE_LENGTH);
    }

    private static boolean containsAny(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    /** Persian and Arabic-Indic digits are normalised before pattern matching (ERD D15). */
    private static String normalizeDigits(String value) {
        StringBuilder normalized = new StringBuilder(value.length());
        for (char character : value.toCharArray()) {
            if (character >= '\u06F0' && character <= '\u06F9') {
                normalized.append((char) ('0' + character - '\u06F0'));
            } else if (character >= '\u0660' && character <= '\u0669') {
                normalized.append((char) ('0' + character - '\u0660'));
            } else {
                normalized.append(character);
            }
        }
        return normalized.toString();
    }
}
