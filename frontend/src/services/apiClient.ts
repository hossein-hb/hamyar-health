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

let csrfTokenPromise: Promise<string> | null = null;

async function csrfToken(): Promise<string> {
  if (!csrfTokenPromise) {
    csrfTokenPromise = (async () => {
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
      csrfTokenPromise = null;
      throw error;
    });
  }
  return csrfTokenPromise;
}

export async function csrfFetch(input: RequestInfo | URL, init: RequestInit = {}): Promise<Response> {
  const method = (init.method || 'GET').toUpperCase();
  const headers = new Headers(init.headers);
  const needsCsrf = !['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method);
  if (!needsCsrf) return fetch(input, { ...init, headers });

  headers.set('X-XSRF-TOKEN', await csrfToken());
  return fetch(input, { ...init, headers });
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

  let response: Response;
  try {
    response = await csrfFetch(url, {
      ...rest,
      credentials: 'include',
      headers: requestHeaders,
      body: body === undefined ? undefined : isFormData ? (body as FormData) : JSON.stringify(body)
    });

    if (response.status === 401 && !skipAuthRefresh && !path.startsWith('/auth/')) {
      const refreshed = await tryRefreshSession();
      if (refreshed) {
        response = await csrfFetch(url, {
          ...rest,
          credentials: 'include',
          headers: requestHeaders,
          body: body === undefined ? undefined : isFormData ? (body as FormData) : JSON.stringify(body)
        });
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
