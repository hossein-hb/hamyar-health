import { normalizeDigits } from './text';

/** Client-side input formats shared by auth and profile forms. */

export function isValidEmail(value: string): boolean {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value.trim());
}

/** Normalizes an Iranian phone to contiguous ASCII digits before validation or submission. */
export function normalizePhone(value: string): string {
  return normalizeDigits(value).replace(/[\s-]/g, '').trim();
}

/** Iranian phone number, 11 digits starting with 0, e.g. 09123456789. Accepts Persian digits. */
export function isValidIranPhone(value: string): boolean {
  return /^0\d{10}$/.test(normalizePhone(value));
}

export function isValidNationalId(value: string): boolean {
  return /^\d{10}$/.test(normalizeDigits(value).trim());
}

export function isValidMedicalLicense(value: string): boolean {
  const normalized = normalizeDigits(value).trim();
  return normalized.length >= 5 && normalized.length <= 20 && /^[A-Za-z0-9-]+$/.test(normalized);
}

export const PHONE_HELPER_TEXT = 'شماره تماس باید ۱۱ رقم و با ۰ شروع شود؛ مانند ۰۹۱۲۳۴۵۶۷۸۹';
export const NATIONAL_ID_HELPER_TEXT = 'کد ملی باید دقیقاً ۱۰ رقم باشد؛ مانند ۰۰۱۲۳۴۵۶۷۸';
export const MEDICAL_LICENSE_HELPER_TEXT =
  'شماره نظام پزشکی باید ۵ تا ۲۰ نویسه شامل حرف انگلیسی، رقم یا خط تیره باشد؛ مانند ۱۲۳۴۵۶';
export const EMAIL_HELPER_TEXT = 'نشانی ایمیل را کامل وارد کنید؛ مانند name@example.com';
