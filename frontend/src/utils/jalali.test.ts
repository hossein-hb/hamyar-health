import { describe, expect, it } from 'vitest';
import {
  addDaysToDateKey,
  dateKeyInTehran,
  dateKeyToJalali,
  formatJalaliDate,
  formatJalaliDateKey,
  gregorianToJalali,
  isJalaliLeapYear,
  isValidJalaliDate,
  jalaliMonthLength,
  jalaliToDateKey,
  jalaliToGregorian
} from './jalali';
import { normalizeDigits, toPersianDigits } from './text';

describe('Jalali calendar conversion', () => {
  it('converts a Gregorian date to the Jalali date', () => {
    expect(gregorianToJalali(2026, 12, 28)).toEqual({ jy: 1405, jm: 10, jd: 7 });
    expect(gregorianToJalali(2024, 3, 20)).toEqual({ jy: 1403, jm: 1, jd: 1 });
  });

  it('round-trips Jalali dates back to Gregorian dates', () => {
    expect(jalaliToGregorian(1405, 10, 7)).toEqual({ gy: 2026, gm: 12, gd: 28 });
    expect(jalaliToDateKey(1403, 1, 1)).toBe('2024-03-20');
    expect(dateKeyToJalali('2024-03-20')).toEqual({ jy: 1403, jm: 1, jd: 1 });
  });

  it('handles leap years and the last day of the year', () => {
    expect(isJalaliLeapYear(1403)).toBe(true);
    expect(jalaliMonthLength(1403, 12)).toBe(30);
    expect(isJalaliLeapYear(1404)).toBe(false);
    expect(jalaliMonthLength(1404, 12)).toBe(29);
    expect(isValidJalaliDate(1404, 12, 30)).toBe(false);
    expect(jalaliToDateKey(1403, 12, 30)).toBe('2025-03-20');
    expect(jalaliToDateKey(1404, 12, 29)).toBe('2026-03-20');
  });

  it('crosses the Jalali year boundary correctly', () => {
    expect(dateKeyToJalali('2025-03-20')).toEqual({ jy: 1403, jm: 12, jd: 30 });
    expect(dateKeyToJalali('2025-03-21')).toEqual({ jy: 1404, jm: 1, jd: 1 });
  });

  it('formats Jalali dates with Persian digits and month names', () => {
    expect(formatJalaliDate(1405, 10, 7)).toBe('۷ دی ۱۴۰۵');
    expect(formatJalaliDate(1405, 10, 7, { withWeekday: true })).toContain('۷ دی ۱۴۰۵');
    expect(formatJalaliDateKey('2026-12-28')).toBe('۷ دی ۱۴۰۵');
  });

  it('computes the Tehran day key and adds days', () => {
    expect(dateKeyInTehran('2026-12-17T21:30:00.000Z')).toBe('2026-12-18');
    expect(addDaysToDateKey('2026-12-30', 3)).toBe('2027-01-02');
  });

  it('normalizes and converts Persian digits', () => {
    expect(toPersianDigits('12345')).toBe('۱۲۳۴۵');
    expect(normalizeDigits('۰۹۱۲۳۴۵۶۷۸۹')).toBe('09123456789');
  });
});
