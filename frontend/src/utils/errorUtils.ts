import { ApiFieldError } from '../types/auth';

const DEFAULT_PERSIAN_ERROR = 'خطایی در انجام عملیات رخ داد. لطفاً دوباره تلاش کنید.';
const NETWORK_PERSIAN_ERROR = 'ارتباط با سرور برقرار نشد. اتصال اینترنت یا وضعیت سرور را بررسی کنید.';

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

export function extractErrorMessage(err: unknown, fallback: string = DEFAULT_PERSIAN_ERROR): string {
  if (!err) return fallback;

  if (typeof err === 'string') {
    const trimmed = err.trim();
    if (!trimmed || looksLikeInternalDetail(trimmed)) return fallback;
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
      if (looksLikeInternalDetail(record.message)) {
        return err instanceof TypeError ? NETWORK_PERSIAN_ERROR : fallback;
      }
      return record.message.trim();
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
        result[fieldObj.field] = fieldObj.message.trim();
      }
    }
  }

  return result;
}
