import { ApiFieldError } from '../types/auth';

export const API_BASE_URL =
  (typeof import.meta !== 'undefined' && import.meta.env?.VITE_API_BASE_URL) || '/api';

export class ApiError extends Error {
  status: number;
  code?: string;
  fieldErrors?: ApiFieldError[];
  details?: unknown;

  constructor(
    message: string,
    status: number,
    code?: string,
    fieldErrors?: ApiFieldError[],
    details?: unknown
  ) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
    this.details = details;
  }
}

const CSRF_COOKIE_NAME = 'XSRF-TOKEN';
const CSRF_HEADER_NAME = 'X-XSRF-TOKEN';
const CSRF_ERROR_CODE = 'AUTH-011';

/**
 * The `XSRF-TOKEN` cookie as the browser currently holds it.
 *
 * This cookie is the single source of truth of the double-submit pair: the server compares
 * `X-XSRF-TOKEN` against exactly this value, so reading it at send time is what keeps the two in
 * step. A value held in memory does not: the server issues a different token whenever a request
 * arrives without the cookie (the rejection of such a request carries a fresh one), and another
 * tab can replace the cookie, while page memory survives both.
 */
function readCsrfCookie(): string | null {
  if (typeof document === 'undefined' || typeof document.cookie !== 'string') return null;
  for (const entry of document.cookie.split(';')) {
    const separator = entry.indexOf('=');
    if (separator < 0 || entry.slice(0, separator).trim() !== CSRF_COOKIE_NAME) continue;
    const value = decodeURIComponent(entry.slice(separator + 1).trim());
    return value || null;
  }
  return null;
}

let csrfBootstrap: Promise<string> | null = null;

/** One `GET /auth/csrf` at a time: concurrent callers share the same bootstrap. */
function bootstrapCsrfToken(): Promise<string> {
  if (!csrfBootstrap) {
    csrfBootstrap = (async () => {
      const response = await fetch(`${API_BASE_URL}/auth/csrf`, { credentials: 'include' });
      if (!response.ok) {
        throw new ApiError('دریافت توکن امنیتی ناموفق بود.', response.status);
      }
      const data: unknown = await response.json();
      if (!data || typeof data !== 'object' || !('token' in data) || typeof data.token !== 'string') {
        throw new ApiError('پاسخ توکن امنیتی نامعتبر است.', response.status);
      }
      return data.token;
    })().catch((error: unknown) => {
      csrfBootstrap = null;
      throw error;
    });
  }
  return csrfBootstrap;
}

/** Drops the bootstrapped token so a later request reads the cookie or bootstraps again. */
export function resetCsrfToken(): void {
  csrfBootstrap = null;
}

/**
 * The token for the next state-changing request: the cookie when the browser has one, otherwise a
 * token fetched once from `GET /auth/csrf` (whose response sets the cookie).
 */
async function csrfToken(): Promise<string> {
  const cookieToken = readCsrfCookie();
  if (cookieToken) return cookieToken;
  const issued = await bootstrapCsrfToken();
  return readCsrfCookie() ?? issued;
}

interface CsrfAttempt {
  response: Response;
  /** The token that was sent, or null for a request that carries none. */
  token: string | null;
}

async function sendWithCsrf(input: RequestInfo | URL, init: RequestInit = {}): Promise<CsrfAttempt> {
  const method = (init.method || 'GET').toUpperCase();
  const headers = new Headers(init.headers);
  if (['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method)) {
    return { response: await fetch(input, { ...init, headers }), token: null };
  }

  const token = await csrfToken();
  headers.set(CSRF_HEADER_NAME, token);
  return { response: await fetch(input, { ...init, headers }), token };
}

export async function csrfFetch(input: RequestInfo | URL, init: RequestInit = {}): Promise<Response> {
  const { response } = await sendWithCsrf(input, init);
  return response;
}

/** True when the response is a CSRF rejection of a state-changing request. */
async function isCsrfRejection(response: Response): Promise<boolean> {
  if (response.status !== 403) return false;
  try {
    const data: unknown = await response.clone().json();
    if (!data || typeof data !== 'object' || !('code' in data)) return false;
    return (data as { code?: unknown }).code === CSRF_ERROR_CODE;
  } catch {
    return false;
  }
}

let refreshPromise: Promise<boolean> | null = null;

async function tryRefreshSession(): Promise<boolean> {
  if (refreshPromise) return refreshPromise;
  refreshPromise = (async () => {
    try {
      const res = await csrfFetch(`${API_BASE_URL}/auth/refresh`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' }
      });
      return res.ok;
    } catch {
      return false;
    } finally {
      refreshPromise = null;
    }
  })();
  return refreshPromise;
}

export interface RequestOptions extends Omit<RequestInit, 'body'> {
  body?: unknown;
  skipAuthRefresh?: boolean;
}

function statusFallbackMessage(status: number): string {
  if (status === 401) return 'نشست کاربری منقضی شده است. لطفاً دوباره وارد شوید.';
  if (status === 403) return 'شما دسترسی لازم برای این عملیات را ندارید.';
  if (status === 404) return 'مورد درخواستی یافت نشد.';
  if (status === 405) return 'این عملیات برای این بخش پشتیبانی نمی‌شود.';
  if (status === 422 || status === 400) return 'اطلاعات واردشده معتبر نیست. لطفاً ورودی‌ها را بررسی کنید.';
  if (status === 503) return 'این سرویس در حال حاضر در دسترس نیست.';
  return 'خطا در ارتباط با سرور. لطفاً دوباره تلاش کنید.';
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { body, headers, skipAuthRefresh = false, ...rest } = options;
  const isFormData = typeof FormData !== 'undefined' && body instanceof FormData;

  const requestHeaders: Record<string, string> = {
    ...(isFormData ? {} : { 'Content-Type': 'application/json' }),
    ...(headers as Record<string, string>)
  };

  const url = `${API_BASE_URL}${path.startsWith('/') ? path : `/${path}`}`;
  const send = () => sendWithCsrf(url, {
    ...rest,
    credentials: 'include',
    headers: requestHeaders,
    body: body === undefined ? undefined : isFormData ? (body as FormData) : JSON.stringify(body)
  });

  let response: Response;
  try {
    let attempt = await send();
    response = attempt.response;

    // A 403 for a request whose XSRF-TOKEN cookie no longer matches the token it carried means the
    // browser's cookie changed underneath the request (another tab logged out, or a concurrent
    // request was issued a different token). Spring Security rejects such a request before it
    // reaches the controller, so replaying it once with the cookie the browser now holds is safe;
    // any other 403 — a role denial, whose cookie did not move — is reported as it is.
    if (attempt.token && await isCsrfRejection(response)) {
      const cookieToken = readCsrfCookie();
      if (cookieToken && cookieToken !== attempt.token) {
        resetCsrfToken();
        attempt = await send();
        response = attempt.response;
      }
    }

    if (response.status === 401 && !skipAuthRefresh && !path.startsWith('/auth/')) {
      const refreshed = await tryRefreshSession();
      if (refreshed) {
        response = (await send()).response;
      }
    }
  } catch {
    throw new ApiError(
      'ارتباط با سرور برقرار نشد. اتصال اینترنت یا وضعیت سرور را بررسی کنید.',
      0,
      'NET-001'
    );
  }

  if (!response.ok) {
    let errorMessage = statusFallbackMessage(response.status);
    let errorCode: string | undefined;
    let fieldErrors: ApiFieldError[] | undefined;
    let errorDetails: unknown;

    try {
      const data = await response.json();
      if (typeof data?.message === 'string' && data.message.trim()) {
        errorMessage = data.message.trim();
      } else if (typeof data?.error === 'string' && data.error.trim()) {
        errorMessage = data.error.trim();
      }
      errorCode = typeof data?.code === 'string' ? data.code : undefined;
      if (Array.isArray(data?.fieldErrors)) {
        fieldErrors = data.fieldErrors;
      }
      errorDetails = data?.fieldErrors ?? data?.details ?? data?.errors;
    } catch {
      // Keep statusFallbackMessage
    }

    throw new ApiError(errorMessage, response.status, errorCode, fieldErrors, errorDetails);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  if (!text) return undefined as T;
  return JSON.parse(text) as T;
}

export interface DownloadedFile {
  blob: Blob;
  fileName: string | null;
  contentType: string | null;
}

function fileNameFromContentDisposition(header: string | null): string | null {
  if (!header) return null;
  const utf8 = header.match(/filename\*=UTF-8''([^;]+)/i);
  if (utf8) {
    try {
      return decodeURIComponent(utf8[1].trim().replace(/^"|"$/g, ''));
    } catch {
      // Fall through to the plain filename parameter.
    }
  }
  const plain = header.match(/filename="?([^";]+)"?/i);
  return plain ? plain[1].trim() : null;
}

/** Fetches an authenticated binary response without exposing a storage URL. */
export async function apiDownload(path: string): Promise<DownloadedFile> {
  const url = `${API_BASE_URL}${path.startsWith('/') ? path : `/${path}`}`;
  const send = () => fetch(url, { credentials: 'include' });
  let response: Response;
  try {
    response = await send();
    if (response.status === 401 && !path.startsWith('/auth/')) {
      const refreshed = await tryRefreshSession();
      if (refreshed) response = await send();
    }
  } catch {
    throw new ApiError(
      'ارتباط با سرور برقرار نشد. اتصال اینترنت یا وضعیت سرور را بررسی کنید.',
      0,
      'NET-001'
    );
  }

  if (!response.ok) {
    let errorMessage = statusFallbackMessage(response.status);
    let errorCode: string | undefined;
    try {
      const data = await response.json();
      if (typeof data?.message === 'string' && data.message.trim()) {
        errorMessage = data.message.trim();
      }
      errorCode = typeof data?.code === 'string' ? data.code : undefined;
    } catch {
      // Keep statusFallbackMessage
    }
    throw new ApiError(errorMessage, response.status, errorCode);
  }

  return {
    blob: await response.blob(),
    fileName: fileNameFromContentDisposition(response.headers.get('content-disposition')),
    contentType: response.headers.get('content-type')
  };
}
