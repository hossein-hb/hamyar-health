import { ApiFieldError } from '../types/auth';
import { MEDICAL_LICENSE_HELPER_TEXT, PHONE_HELPER_TEXT } from './validation';

const DEFAULT_PERSIAN_ERROR = 'خطایی در انجام عملیات رخ داد. لطفاً دوباره تلاش کنید.';
const NETWORK_PERSIAN_ERROR = 'ارتباط با سرور برقرار نشد. اتصال اینترنت یا وضعیت سرور را بررسی کنید.';
const GENERIC_FIELD_ERROR = 'مقدار واردشده معتبر نیست. لطفاً ورودی را بررسی کنید.';

/** Understandable Persian messages for common fields when the server returns a raw pattern. */
const FIELD_FALLBACKS: Record<string, string> = {
  email: 'نشانی ایمیل معتبر نیست. نمونه صحیح: name@example.com',
  phone: PHONE_HELPER_TEXT,
  nationalId: 'کد ملی باید دقیقاً ۱۰ رقم باشد.',
  licenseNumber: MEDICAL_LICENSE_HELPER_TEXT,
  medicalLicense: MEDICAL_LICENSE_HELPER_TEXT,
  password: 'رمز عبور باید حداقل ۸ کاراکتر و شامل حرف و عدد باشد.',
  fullName: 'نام و نام خانوادگی را کامل وارد کنید.',
  hours: 'ساعت باید عددی بین ۰ تا ۲۴ باشد.',
  minutes: 'دقیقه باید عددی بین ۰ تا ۵۹ باشد.'
};

function looksLikeInternalDetail(msg: string): boolean {
  const lower = msg.toLowerCase();
  return (
    lower.includes('failed to fetch') ||
    lower.includes('networkerror') ||
    lower.includes('load failed') ||
    lower.includes('econnrefused') ||
    lower.includes('unexpected token') ||
    lower.includes('json.parse') ||
    /\bat\s+\S+\s+\(/.test(msg) ||
    lower.includes('exception:') ||
    lower.includes('stacktrace')
  );
}

/**
 * True for raw regex patterns and English technical validation text that users must not see.
 * Messages written in Persian are kept as they are.
 */
export function looksLikeTechnicalValidationMessage(msg: string): boolean {
  const trimmed = msg.trim();
  if (!trimmed) return false;
  if (/[\^$\\]|\[[^\]]*\]|\{[^}]*\}|\(\?|\\d|\\w/.test(trimmed)) return true;
  if (/regex|regexp|pattern|must match|must be|must not|should be|invalid|not valid|constraint|size must/i.test(trimmed)) {
    return true;
  }
  // Latin-only technical text: the UI is Persian.
  if (!/[\u0600-\u06FF]/.test(trimmed) && /[A-Za-z]/.test(trimmed)) return true;
  return false;
}

/** Converts a server field error to a clear Persian message. */
export function friendlyFieldErrorMessage(field: string | undefined, message: string): string {
  const trimmed = message.trim();
  if (!trimmed || looksLikeInternalDetail(trimmed) || looksLikeTechnicalValidationMessage(trimmed)) {
    return (field && FIELD_FALLBACKS[field]) || GENERIC_FIELD_ERROR;
  }
  return trimmed;
}

export function extractErrorMessage(err: unknown, fallback: string = DEFAULT_PERSIAN_ERROR): string {
  if (!err) return fallback;

  if (typeof err === 'string') {
    const trimmed = err.trim();
    if (!trimmed || looksLikeInternalDetail(trimmed) || looksLikeTechnicalValidationMessage(trimmed)) {
      return fallback;
    }
    return trimmed;
  }

  if (typeof err === 'object') {
    const record = err as Record<string, unknown>;
    if (record.status === 0 || record.code === 'NET-001') {
      return typeof record.message === 'string' && record.message.trim()
        ? record.message
        : NETWORK_PERSIAN_ERROR;
    }

    if (typeof record.message === 'string' && record.message.trim()) {
      const message = record.message.trim();
      if (looksLikeInternalDetail(message)) {
        return err instanceof TypeError ? NETWORK_PERSIAN_ERROR : fallback;
      }
      if (looksLikeTechnicalValidationMessage(message)) {
        return fallback;
      }
      return message;
    }
  }

  return fallback;
}

export function extractFieldErrors(err: unknown): Record<string, string> {
  const result: Record<string, string> = {};
  if (!err || typeof err !== 'object') return result;

  const record = err as Record<string, unknown>;
  const rawList = record.fieldErrors ?? record.details ?? record.errors;
  if (!Array.isArray(rawList)) return result;

  for (const item of rawList) {
    if (item && typeof item === 'object') {
      const fieldObj = item as Partial<ApiFieldError>;
      if (typeof fieldObj.field === 'string' && typeof fieldObj.message === 'string' && fieldObj.message.trim()) {
        result[fieldObj.field] = friendlyFieldErrorMessage(fieldObj.field, fieldObj.message);
      }
    }
  }

  return result;
}
