/** Persian digit and number helpers shared by all screens. */

export const PERSIAN_DIGITS = '۰۱۲۳۴۵۶۷۸۹';
const ARABIC_DIGITS = '٠١٢٣٤٥٦٧٨٩';

/** Converts ASCII digits in a string or number to Persian digits. */
export function toPersianDigits(value: string | number): string {
  return String(value).replace(/[0-9]/g, (digit) => PERSIAN_DIGITS[Number(digit)]);
}

/** Converts Persian and Arabic digits to ASCII digits for validation and API payloads. */
export function normalizeDigits(value: string): string {
  return value.replace(/[۰-۹٠-٩]/g, (digit) => {
    const persianIndex = PERSIAN_DIGITS.indexOf(digit);
    if (persianIndex >= 0) return String(persianIndex);
    const arabicIndex = ARABIC_DIGITS.indexOf(digit);
    return arabicIndex >= 0 ? String(arabicIndex) : digit;
  });
}

/** Formats a number with Persian digits and grouping. */
export function formatPersianNumber(
  value: number,
  options: Intl.NumberFormatOptions = {}
): string {
  if (!Number.isFinite(value)) return '—';
  return value.toLocaleString('fa-IR', options);
}

/** Persian digits without grouping, for calendar days, hours and minutes. */
export function formatPersianPlainNumber(value: number): string {
  return formatPersianNumber(value, { useGrouping: false });
}
