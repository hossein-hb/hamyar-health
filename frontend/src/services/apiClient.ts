export const API_BASE_URL =
  (typeof import.meta !== 'undefined' && import.meta.env?.VITE_API_BASE_URL) || '/api';

export class ApiError extends Error {
  status: number;
  code?: string;
  details?: unknown;

  constructor(message: string, status: number, code?: string, details?: unknown) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.details = details;
  }
}

let refreshPromise: Promise<boolean> | null = null;

async function tryRefreshSession(): Promise<boolean> {
  if (refreshPromise) return refreshPromise;
  refreshPromise = (async () => {
    try {
      const res = await fetch(`${API_BASE_URL}/auth/refresh`, {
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

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { body, headers, skipAuthRefresh = false, ...rest } = options;
  const isFormData = typeof FormData !== 'undefined' && body instanceof FormData;

  const requestHeaders: Record<string, string> = {
    ...(isFormData ? {} : { 'Content-Type': 'application/json' }),
    ...(headers as Record<string, string>)
  };

  const url = `${API_BASE_URL}${path.startsWith('/') ? path : `/${path}`}`;

  let response = await fetch(url, {
    ...rest,
    credentials: 'include',
    headers: requestHeaders,
    body: body === undefined ? undefined : isFormData ? (body as FormData) : JSON.stringify(body)
  });

  if (response.status === 401 && !skipAuthRefresh && !path.startsWith('/auth/')) {
    const refreshed = await tryRefreshSession();
    if (refreshed) {
      response = await fetch(url, {
        ...rest,
        credentials: 'include',
        headers: requestHeaders,
        body: body === undefined ? undefined : isFormData ? (body as FormData) : JSON.stringify(body)
      });
    }
  }

  if (!response.ok) {
    let errorMessage = 'خطا در ارتباط با سرور';
    let errorCode: string | undefined;
    let errorDetails: unknown;

    try {
      const data = await response.json();
      errorMessage = data.message || data.error || errorMessage;
      errorCode = data.code;
      errorDetails = data.details || data.errors;
    } catch {
      if (response.status === 401) errorMessage = 'نشست کاربری منقضی شده است. لطفاً دوباره وارد شوید.';
      else if (response.status === 403) errorMessage = 'شما دسترسی لازم برای این عملیات را ندارید.';
      else if (response.status === 404) errorMessage = 'مورد درخواستی یافت نشد.';
      else if (response.status === 503) errorMessage = 'این سرویس در حال حاضر در دسترس نیست.';
    }

    throw new ApiError(errorMessage, response.status, errorCode, errorDetails);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  if (!text) return undefined as T;
  return JSON.parse(text) as T;
}
