import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const jsonResponse = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' }
  });

describe('same-origin authentication HTTP integration', () => {
  let fetchMock: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    vi.resetModules();
    localStorage.clear();
    fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('sends one CSRF-protected public OTP request and preserves a real 403', async () => {
    fetchMock
      .mockResolvedValueOnce(jsonResponse({ token: 'csrf-test-token' }))
      .mockResolvedValueOnce(jsonResponse({
        status: 403,
        code: 'AUTH-011',
        message: 'Forbidden',
        fieldErrors: []
      }, 403));

    const { authService } = await import('./authService');
    authService.setMockMode(false);

    await expect(authService.sendOtp('person@example.test', 'PASSWORD_RESET'))
      .rejects.toMatchObject({ status: 403, code: 'AUTH-011' });

    expect(fetchMock).toHaveBeenCalledTimes(2);
    const [url, init] = fetchMock.mock.calls[1] as [string, RequestInit];
    expect(url).toBe('/api/auth/password/send-code');
    expect(init.method).toBe('POST');
    expect(init.credentials).toBe('include');
    expect(JSON.parse(String(init.body))).toEqual({ email: 'person@example.test' });
    const headers = new Headers(init.headers);
    expect(headers.get('X-XSRF-TOKEN')).toBe('csrf-test-token');
    expect(headers.has('Authorization')).toBe(false);
  });

  it('does not interpret a permission 403 as an expired session', async () => {
    fetchMock
      .mockResolvedValueOnce(jsonResponse({ token: 'csrf-test-token' }))
      .mockResolvedValueOnce(jsonResponse({
        status: 403,
        code: 'AUTH-011',
        message: 'Forbidden',
        fieldErrors: []
      }, 403));
    const { apiRequest } = await import('./apiClient');

    await expect(apiRequest('/protected', { method: 'POST' }))
      .rejects.toMatchObject({ status: 403 });
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(fetchMock.mock.calls[1][0]).toBe('/api/protected');
  });

  it('refreshes once for an expired protected request and retries that request once', async () => {
    fetchMock
      .mockResolvedValueOnce(jsonResponse({ token: 'csrf-test-token' }))
      .mockResolvedValueOnce(jsonResponse({ status: 401, code: 'AUTH-002' }, 401))
      .mockResolvedValueOnce(jsonResponse({ user: { id: 1 } }))
      .mockResolvedValueOnce(jsonResponse({ result: 'ok' }));
    const { apiRequest } = await import('./apiClient');

    await expect(apiRequest('/protected', { method: 'POST' })).resolves.toEqual({ result: 'ok' });
    expect(fetchMock).toHaveBeenCalledTimes(4);
    expect(fetchMock.mock.calls[2][0]).toBe('/api/auth/refresh');
    expect(fetchMock.mock.calls[3][0]).toBe('/api/protected');
  });

  it('coalesces refreshes for concurrent protected requests', async () => {
    const requestCounts = new Map<string, number>();
    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      const url = String(input);
      if (url.endsWith('/auth/csrf')) return jsonResponse({ token: 'csrf-test-token' });
      if (url.endsWith('/auth/refresh')) return jsonResponse({ user: { id: 1 } });
      const count = (requestCounts.get(url) || 0) + 1;
      requestCounts.set(url, count);
      return count === 1
        ? jsonResponse({ status: 401, code: 'AUTH-002' }, 401)
        : jsonResponse({ result: url });
    });
    const { apiRequest } = await import('./apiClient');

    await expect(Promise.all([
      apiRequest('/protected/a'),
      apiRequest('/protected/b')
    ])).resolves.toEqual([
      { result: '/api/protected/a' },
      { result: '/api/protected/b' }
    ]);

    const refreshCalls = fetchMock.mock.calls.filter(([url]) => String(url).endsWith('/auth/refresh'));
    expect(refreshCalls).toHaveLength(1);
    expect(fetchMock).toHaveBeenCalledTimes(6);
  });

  it('does not send refresh requests for an anonymous visitor', async () => {
    const { authService } = await import('./authService');
    authService.setMockMode(false);

    await authService.restoreSession();

    expect(fetchMock).not.toHaveBeenCalled();
    expect(authService.getCurrentUser()).toBeNull();
  });

  it('coalesces concurrent restoration and treats an invalid refresh cookie as logged out', async () => {
    localStorage.setItem('hamyar_current_user', JSON.stringify({
      id: 8,
      email: 'cached@example.test',
      fullName: 'Cached profile',
      role: 'PATIENT'
    }));
    fetchMock
      .mockResolvedValueOnce(jsonResponse({ token: 'csrf-test-token' }))
      .mockResolvedValueOnce(jsonResponse({
        status: 401,
        code: 'AUTH-002',
        message: 'Invalid refresh token',
        fieldErrors: []
      }, 401));

    const { authService } = await import('./authService');
    authService.setMockMode(false);
    expect(authService.getCurrentUser()).toBeNull();

    await Promise.all([authService.restoreSession(), authService.restoreSession()]);
    await authService.restoreSession();

    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(fetchMock.mock.calls[1][0]).toBe('/api/auth/refresh');
    expect(authService.getCurrentUser()).toBeNull();
    expect(localStorage.getItem('hamyar_current_user')).toBeNull();
  });

  it('restores a valid cookie session without requiring tokens in local storage', async () => {
    localStorage.setItem('hamyar_current_user', JSON.stringify({
      id: 9,
      email: 'member@example.test',
      fullName: 'Member',
      role: 'PATIENT'
    }));
    fetchMock
      .mockResolvedValueOnce(jsonResponse({ token: 'csrf-test-token' }))
      .mockResolvedValueOnce(jsonResponse({
        user: { id: 9, email: 'member@example.test', fullName: 'Member', role: 'PATIENT' },
        tokenType: 'Bearer',
        expiresIn: 900
      }));

    const { authService } = await import('./authService');
    authService.setMockMode(false);

    await authService.restoreSession();

    expect(authService.getCurrentUser()?.email).toBe('member@example.test');
    expect(localStorage.getItem('hamyar_access_token')).toBeNull();
    expect(localStorage.getItem('hamyar_refresh_token')).toBeNull();
  });
});
