import { formatPersianPlainNumber, toPersianDigits } from './text';

/**
 * Jalali (Solar Hijri) calendar conversion and formatting.
 *
 * The conversion uses the standard jalaali break table and covers leap years and year
 * boundaries. All dates that the backend stores stay Gregorian ISO instants (UTC); the Jalali
 * calendar is used only at the presentation and selection layer.
 */

export const APP_TIME_ZONE = 'Asia/Tehran';

export const JALALI_MONTH_NAMES = [
  'فروردین',
  'اردیبهشت',
  'خرداد',
  'تیر',
  'مرداد',
  'شهریور',
  'مهر',
  'آبان',
  'آذر',
  'دی',
  'بهمن',
  'اسفند'
] as const;

/** Weekday names ordered from Saturday (first day of the Persian week) to Friday. */
export const JALALI_WEEKDAY_NAMES = [
  'شنبه',
  'یکشنبه',
  'دوشنبه',
  'سه‌شنبه',
  'چهارشنبه',
  'پنجشنبه',
  'جمعه'
] as const;

export const JALALI_WEEKDAY_SHORT_NAMES = ['ش', 'ی', 'د', 'س', 'چ', 'پ', 'ج'] as const;

const JALALI_BREAKS = [
  -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210, 1635, 2060, 2097, 2192, 2262, 2324,
  2394, 2456, 3178
];

const div = (a: number, b: number): number => Math.trunc(a / b);
const mod = (a: number, b: number): number => a - Math.trunc(a / b) * b;

export interface JalaliDate {
  jy: number;
  jm: number;
  jd: number;
}

export interface GregorianDate {
  gy: number;
  gm: number;
  gd: number;
}

function jalCal(jy: number): { leap: number; gy: number; march: number } {
  const bl = JALALI_BREAKS.length;
  const gy = jy + 621;
  let leapJ = -14;
  let jp = JALALI_BREAKS[0];
  let jm = 0;
  let jump = 0;
  if (jy < jp || jy >= JALALI_BREAKS[bl - 1]) {
    throw new Error(`Invalid Jalali year ${jy}`);
  }
  for (let i = 1; i < bl; i += 1) {
    jm = JALALI_BREAKS[i];
    jump = jm - jp;
    if (jy < jm) break;
    leapJ = leapJ + div(jump, 33) * 8 + div(mod(jump, 33), 4);
    jp = jm;
  }
  let n = jy - jp;
  leapJ = leapJ + div(n, 33) * 8 + div(mod(n, 33) + 3, 4);
  if (mod(jump, 33) === 4 && jump - n === 4) leapJ += 1;
  const leapG = div(gy, 4) - div((div(gy, 100) + 1) * 3, 4) - 150;
  const march = 20 + leapJ - leapG;
  if (jump - n < 6) n = n - jump + div(jump + 4, 33) * 33;
  let leap = mod(mod(n + 1, 33) - 1, 4);
  if (leap === -1) leap = 4;
  return { leap, gy, march };
}

function g2d(gy: number, gm: number, gd: number): number {
  let d =
    div((gy + div(gm - 8, 6) + 100100) * 1461, 4) +
    div(153 * mod(gm + 9, 12) + 2, 5) +
    gd -
    34840408;
  d = d - div(div(gy + 100100 + div(gm - 8, 6), 100) * 3, 4) + 752;
  return d;
}

function d2g(jdn: number): GregorianDate {
  let j = 4 * jdn + 139361631;
  j = j + div(div(4 * jdn + 183187720, 146097) * 3, 4) * 4 - 3908;
  const i = div(mod(j, 1461), 4) * 5 + 308;
  const gd = div(mod(i, 153), 5) + 1;
  const gm = mod(div(i, 153), 12) + 1;
  const gy = div(j, 1461) - 100100 + div(8 - gm, 6);
  return { gy, gm, gd };
}

function j2d(jy: number, jm: number, jd: number): number {
  const r = jalCal(jy);
  return g2d(r.gy, 3, r.march) + (jm - 1) * 31 - div(jm, 7) * (jm - 7) + jd - 1;
}

function d2j(jdn: number): JalaliDate {
  const gy = d2g(jdn).gy;
  let jy = gy - 621;
  const r = jalCal(jy);
  const jdn1f = g2d(gy, 3, r.march);
  let k = jdn - jdn1f;
  if (k >= 0) {
    if (k <= 185) {
      return { jy, jm: 1 + div(k, 31), jd: mod(k, 31) + 1 };
    }
    k -= 186;
  } else {
    jy -= 1;
    k += 179;
    if (r.leap === 1) k += 1;
  }
  return { jy, jm: 7 + div(k, 30), jd: mod(k, 30) + 1 };
}

export function gregorianToJalali(gy: number, gm: number, gd: number): JalaliDate {
  return d2j(g2d(gy, gm, gd));
}

export function jalaliToGregorian(jy: number, jm: number, jd: number): GregorianDate {
  return d2g(j2d(jy, jm, jd));
}

export function isJalaliLeapYear(jy: number): boolean {
  return jalCal(jy).leap === 0;
}

export function jalaliMonthLength(jy: number, jm: number): number {
  if (jm <= 6) return 31;
  if (jm <= 11) return 30;
  return isJalaliLeapYear(jy) ? 30 : 29;
}

export function isValidJalaliDate(jy: number, jm: number, jd: number): boolean {
  if (!Number.isInteger(jy) || !Number.isInteger(jm) || !Number.isInteger(jd)) return false;
  if (jm < 1 || jm > 12 || jd < 1) return false;
  try {
    return jd <= jalaliMonthLength(jy, jm);
  } catch {
    return false;
  }
}

const pad2 = (value: number): string => String(value).padStart(2, '0');

/** Gregorian calendar day key (YYYY-MM-DD) of a Jalali date. */
export function jalaliToDateKey(jy: number, jm: number, jd: number): string {
  if (!isValidJalaliDate(jy, jm, jd)) return '';
  const { gy, gm, gd } = jalaliToGregorian(jy, jm, jd);
  return `${gy}-${pad2(gm)}-${pad2(gd)}`;
}

/** Jalali date of a Gregorian calendar day key (YYYY-MM-DD). */
export function dateKeyToJalali(value: string): JalaliDate | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value.trim());
  if (!match) return null;
  const gy = Number(match[1]);
  const gm = Number(match[2]);
  const gd = Number(match[3]);
  const date = new Date(Date.UTC(gy, gm - 1, gd));
  if (
    date.getUTCFullYear() !== gy ||
    date.getUTCMonth() !== gm - 1 ||
    date.getUTCDate() !== gd
  ) {
    return null;
  }
  return gregorianToJalali(gy, gm, gd);
}

/** Gregorian calendar day key of an instant in the Tehran time zone. */
export function dateKeyInTehran(value: Date | string = new Date()): string {
  const date = value instanceof Date ? value : new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: APP_TIME_ZONE,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  }).formatToParts(date);
  const pick = (type: string) => parts.find((part) => part.type === type)?.value ?? '';
  return `${pick('year')}-${pick('month')}-${pick('day')}`;
}

export function todayDateKey(): string {
  return dateKeyInTehran(new Date());
}

/** Adds calendar days to a Gregorian day key; the result stays a day key. */
export function addDaysToDateKey(key: string, days: number): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(key);
  if (!match) return '';
  const date = new Date(Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3])));
  date.setUTCDate(date.getUTCDate() + days);
  return `${date.getUTCFullYear()}-${pad2(date.getUTCMonth() + 1)}-${pad2(date.getUTCDate())}`;
}

/** Weekday index (0 = Saturday … 6 = Friday) of a Gregorian day key. */
export function jalaliWeekdayIndex(jy: number, jm: number, jd: number): number {
  const { gy, gm, gd } = jalaliToGregorian(jy, jm, jd);
  const jsDay = new Date(Date.UTC(gy, gm - 1, gd)).getUTCDay(); // 0 = Sunday … 6 = Saturday
  return (jsDay + 1) % 7;
}

export interface FormatJalaliOptions {
  withWeekday?: boolean;
}

/** Formats a Jalali date in Persian, for example «جمعه ۱۸ دی ۱۴۰۵». */
export function formatJalaliDate(
  jy: number,
  jm: number,
  jd: number,
  options: FormatJalaliOptions = {}
): string {
  if (!isValidJalaliDate(jy, jm, jd)) return '—';
  const datePart = `${formatPersianPlainNumber(jd)} ${JALALI_MONTH_NAMES[jm - 1]} ${formatPersianPlainNumber(jy)}`;
  if (!options.withWeekday) return datePart;
  const weekday = JALALI_WEEKDAY_NAMES[jalaliWeekdayIndex(jy, jm, jd)];
  return `${weekday} ${datePart}`;
}

/** Formats a Gregorian day key as a Jalali date. */
export function formatJalaliDateKey(key: string, options: FormatJalaliOptions = {}): string {
  const jalali = dateKeyToJalali(key);
  if (!jalali) return '—';
  return formatJalaliDate(jalali.jy, jalali.jm, jalali.jd, options);
}

/** Short Jalali label of a Gregorian day key, for day chips: «جمعه ۱۸ دی». */
export function formatJalaliDayChip(key: string): string {
  const jalali = dateKeyToJalali(key);
  if (!jalali) return key;
  const weekday = JALALI_WEEKDAY_NAMES[jalaliWeekdayIndex(jalali.jy, jalali.jm, jalali.jd)];
  return `${weekday} ${formatPersianPlainNumber(jalali.jd)} ${JALALI_MONTH_NAMES[jalali.jm - 1]}`;
}

/** Formats a Jalali date for an <input> value, for example «۱۸ دی ۱۴۰۵». */
export function formatJalaliInputValue(key: string): string {
  return formatJalaliDateKey(key);
}

/** Parses the Persian display value back to a Gregorian key when needed. */
export function formatJalaliFromIso(iso?: string | null): string {
  if (!iso) return '—';
  const key = dateKeyInTehran(iso);
  if (!key) return '—';
  return formatJalaliDateKey(key, { withWeekday: true });
}

export function persianDigits(value: string | number): string {
  return toPersianDigits(value);
}
