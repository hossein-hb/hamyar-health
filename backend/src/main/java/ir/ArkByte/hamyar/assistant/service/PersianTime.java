package ir.ArkByte.hamyar.assistant.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Spoken-friendly Persian (Jalali) date and time, e.g. «فردا، یکشنبه ۱۴ آذر، ساعت ۱۰:۳۰». */
final class PersianTime {

    private static final String[] MONTHS = {"فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"};
    private static final String[] DAYS = {"دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه", "شنبه",
            "یکشنبه"};   // indexed by DayOfWeek.getValue() - 1

    private PersianTime() {
    }

    static String describe(Instant instant, Instant now, ZoneId zone) {
        ZonedDateTime when = instant.atZone(zone);
        LocalDate today = LocalDate.ofInstant(now, zone);
        int[] j = toJalali(when.getYear(), when.getMonthValue(), when.getDayOfMonth());
        String relative = when.toLocalDate().equals(today) ? "امروز، "
                : when.toLocalDate().equals(today.plusDays(1)) ? "فردا، " : "";
        return relative + DAYS[when.getDayOfWeek().getValue() - 1] + " " + digits(j[2]) + " "
                + MONTHS[j[1] - 1] + "، ساعت "
                + digits(String.format("%02d:%02d", when.getHour(), when.getMinute()));
    }

    /** Gregorian to Jalali (arithmetic algorithm, checked against jdatetime for 2020-2028). */
    static int[] toJalali(int gy, int gm, int gd) {
        int[] cumulative = {0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334};
        int gy2 = gm > 2 ? gy + 1 : gy;
        int days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd
                + cumulative[gm - 1];
        int jy = -1595 + 33 * (days / 12053);
        days %= 12053;
        jy += 4 * (days / 1461);
        days %= 1461;
        if (days > 365) {
            jy += (days - 1) / 365;
            days = (days - 1) % 365;
        }
        int jm = days < 186 ? 1 + days / 31 : 7 + (days - 186) / 30;
        int jd = 1 + (days < 186 ? days % 31 : (days - 186) % 30);
        return new int[] {jy, jm, jd};
    }

    private static String digits(int value) {
        return digits(Integer.toString(value));
    }

    private static String digits(String ascii) {
        StringBuilder out = new StringBuilder();
        for (char c : ascii.toCharArray()) {
            out.append(c >= '0' && c <= '9' ? (char) ('۰' + (c - '0')) : c);
        }
        return out.toString();
    }
}
