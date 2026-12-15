import { ApiError, csrfFetch, resetCsrfToken } from './apiClient';
import {
  User,
  UserRole,
  AuthResponse,
  ApiErrorResponse,
  OtpPurpose,
  OtpTokenResponse,
  VerifyOtpResponse,
  RegisterRequest,
  ResetPasswordRequest,
  PasswordResetResponse
} from '../types/auth';

const STORAGE_TOKEN_KEY = 'hamyar_access_token';
const STORAGE_REFRESH_TOKEN_KEY = 'hamyar_refresh_token';
const STORAGE_USER_KEY = 'hamyar_current_user';
const API_BASE_URL = (typeof import.meta !== 'undefined' && import.meta.env?.VITE_API_BASE_URL) || '/api';

interface StoredOtpData {
  code: string;
  purpose: OtpPurpose;
  expiresAt: number; // timestamp in ms
  requestToken: string;
  signupOrResetToken?: string;
}

type AuthListener = (user: User | null) => void;

class AuthService {
  private currentUser: User | null = null;
  private accessToken: string | null = null;
  private listeners: Set<AuthListener> = new Set();
  private hasStoredSessionHint = false;
  private restoreAttempted = false;
  private restoreSessionPromise: Promise<void> | null = null;

  // Simulated OTP cache for unit tests: key is email:purpose
  private otpStore: Map<string, StoredOtpData> = new Map();
  // Simulated registered users for unit tests
  private mockUsers: Map<string, { user: User; password: string }> = new Map();

  // Active request tokens per email:purpose
  private activeRequestTokens: Map<string, string> = new Map();

  // Real backend by default; unit tests can call setMockMode(true)
  private useMockMode: boolean = false;

  constructor() {
    this.init();
  }

  public setMockMode(enabled: boolean): void {
    this.useMockMode = enabled;
  }

  private init(): void {
    try {
      const storedUser = localStorage.getItem(STORAGE_USER_KEY);
      // The persisted profile only signals that a cookie session may exist. It is never
      // treated as authenticated until the backend validates the HttpOnly refresh cookie.
      this.hasStoredSessionHint = Boolean(storedUser && JSON.parse(storedUser)?.id);
    } catch {
      // Storage unavailable in private browsing or restricted sandbox
    }

    // Seed default mock user for password reset testing
    this.mockUsers.set('patient@hamyar.ir', {
      user: {
        id: 1,
        email: 'patient@hamyar.ir',
        fullName: 'احمد رضایی',
        role: 'PATIENT',
        phone: '09121234567',
        birthDate: '1330/05/12',
        createdAt: '1402/10/01'
      },
      password: 'Password123'
    });
    this.mockUsers.set('doctor@hamyar.ir', {
      user: {
        id: 2,
        email: 'doctor@hamyar.ir',
        fullName: 'دکتر سارا فرهادی',
        role: 'DOCTOR',
        phone: '09129876543',
        medicalLicense: '987654',
        specialtyId: 1,
        createdAt: '1402/10/01'
      },
      password: 'DoctorPass123'
    });
  }

  private notify(): void {
    this.listeners.forEach((listener) => {
      try {
        listener(this.currentUser);
      } catch (err) {
        console.error('Error in auth listener:', err);
      }
    });
  }

  public subscribe(listener: AuthListener): () => void {
    this.listeners.add(listener);
    return () => {
      this.listeners.delete(listener);
    };
  }

  public getCurrentUser(): User | null {
    return this.currentUser;
  }

  /** Revalidate the HttpOnly cookie session before rendering protected screens. */
  public restoreSession(): Promise<void> {
    if (this.useMockMode || !this.hasStoredSessionHint || this.restoreAttempted) {
      return this.restoreSessionPromise ?? Promise.resolve();
    }
    if (this.restoreSessionPromise) return this.restoreSessionPromise;
    this.restoreAttempted = true;

    const wrapped = this.restoreSessionFromCookie().finally(() => {
      this.restoreSessionPromise = null;
    });
    this.restoreSessionPromise = wrapped;
    return wrapped;
  }

  private async restoreSessionFromCookie(): Promise<void> {
    try {
      const response = await csrfFetch(`${API_BASE_URL}/auth/refresh`, { method: 'POST', credentials: 'include' });
      if (response.status === 401) {
        this.clearLocalSession();
        return;
      }
      if (!response.ok) {
        // A permission/CSRF/server response does not prove that the refresh credential is
        // invalid. Keep the cookie untouched, but do not trust a cached profile in memory.
        this.currentUser = null;
        this.accessToken = null;
        this.notify();
        return;
      }
      const session = await response.json();
      if (session?.user) this.saveAuthSession(session);
      else this.clearLocalSession();
    } catch {
      this.currentUser = null;
      this.accessToken = null;
      this.notify();
    }
  }

  private clearLocalSession(): void {
    this.accessToken = null; this.currentUser = null;
    this.hasStoredSessionHint = false;
    try { localStorage.removeItem(STORAGE_TOKEN_KEY); localStorage.removeItem(STORAGE_REFRESH_TOKEN_KEY); localStorage.removeItem(STORAGE_USER_KEY); } catch { /* storage may be unavailable */ }
    this.notify();
  }

  public getAccessToken(): string | null {
    return this.accessToken;
  }

  public isAuthenticated(): boolean {
    return Boolean(this.currentUser);
  }

  /**
   * Helper to format an API error response adhering to Appendix B standard contract.
   */
  public createApiError(
    status: number,
    code: string,
    message: string,
    fieldErrors: Array<{ field: string; message: string }> = []
  ): ApiError {
    return new ApiError(message, status, code, fieldErrors);
  }

  private toApiError(errJson: any, status: number, fallbackCode: string, fallbackMessage: string): ApiError {
    const message =
      (typeof errJson?.message === 'string' && errJson.message.trim()) ||
      (typeof errJson?.error === 'string' && errJson.error.trim()) ||
      fallbackMessage;
    const code = typeof errJson?.code === 'string' ? errJson.code : fallbackCode;
    const fieldErrors = Array.isArray(errJson?.fieldErrors) ? errJson.fieldErrors : [];
    return new ApiError(message, errJson?.status || status, code, fieldErrors);
  }

  /**
   * Step 1: Send OTP to Email (Aligned with POST /auth/register/send-code and POST /auth/password/send-code)
   */
  public async sendOtp(email: string, purpose: OtpPurpose): Promise<OtpTokenResponse> {
    const normalizedEmail = email.trim().toLowerCase();

    // Email validation
    const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
    if (!normalizedEmail || !emailRegex.test(normalizedEmail)) {
      throw this.createApiError(422, 'VAL-010', 'فرمت آدرس ایمیل نامعتبر است.', [
        { field: 'email', message: 'لطفاً یک آدرس ایمیل معتبر وارد کنید.' }
      ]);
    }

    if (this.useMockMode) {
      return this.mockSendOtp(normalizedEmail, purpose);
    }

    const endpoint =
      purpose === 'REGISTRATION' ? '/auth/register/send-code' : '/auth/password/send-code';

    try {
      const response = await csrfFetch(`${API_BASE_URL}${endpoint}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({ email: normalizedEmail })
      });

      if (response.ok) {
        const data: OtpTokenResponse = await response.json();
        this.activeRequestTokens.set(`${normalizedEmail}:${purpose}`, data.token);
        return {
          ...data,
          expiresIn: 120
        };
      }

      const errJson = await response.json().catch(() => null);
      throw this.toApiError(errJson, response.status, 'SRV-001', 'خطای برقراری ارتباط با سرور');
    } catch (err: unknown) {
      if (err instanceof ApiError) {
        throw err;
      }
      throw this.createApiError(
        0,
        'NET-001',
        'ارتباط با سرور برقرار نشد. اتصال اینترنت یا وضعیت سرور را بررسی کنید.'
      );
    }
  }

  private mockSendOtp(email: string, purpose: OtpPurpose): OtpTokenResponse {
    if (purpose === 'REGISTRATION' && this.mockUsers.has(email)) {
      throw this.createApiError(409, 'BIZ-001', 'این آدرس ایمیل قبلاً در سامانه ثبت شده است.', [
        { field: 'email', message: 'حساب کاربری با این ایمیل از قبل موجود است.' }
      ]);
    }

    const generatedCode = Math.floor(100000 + Math.random() * 900000).toString();
    const expiresInSeconds = 120;
    const expiresAt = Date.now() + expiresInSeconds * 1000;
    const requestToken = `mock_req_token_${Date.now()}_${Math.random().toString(36).substring(2, 9)}`;

    const cacheKey = `${email}:${purpose}`;
    this.otpStore.set(cacheKey, {
      code: generatedCode,
      purpose,
      expiresAt,
      requestToken
    });
    this.activeRequestTokens.set(cacheKey, requestToken);

    console.info(`[Hamyar Auth Mock] OTP sent to ${email} for ${purpose}: ${generatedCode}`);

    return {
      token: requestToken,
      success: true,
      message: `کد تأیید ۶ رقمی با موفقیت به ایمیل ${email} ارسال گردید.`,
      expiresIn: expiresInSeconds
    };
  }

  /**
   * Helper to retrieve generated OTP for prototype demo / testing
   */
  public getLastGeneratedOtp(email: string, purpose: OtpPurpose): string | null {
    const key = `${email.trim().toLowerCase()}:${purpose}`;
    const entry = this.otpStore.get(key);
    return entry ? entry.code : null;
  }

  /**
   * Get active request token for a given email and purpose
   */
  public getActiveRequestToken(email: string, purpose: OtpPurpose): string | undefined {
    return this.activeRequestTokens.get(`${email.trim().toLowerCase()}:${purpose}`);
  }

  /**
   * Step 2: Verify Email OTP (Aligned with POST /auth/register/verify-code and POST /auth/password/verify-code)
   */
  public async verifyOtp(
    email: string,
    code: string,
    purpose: OtpPurpose,
    requestToken?: string
  ): Promise<VerifyOtpResponse> {
    const normalizedEmail = email.trim().toLowerCase();
    const cleanedCode = code.trim();
    const resolvedRequestToken =
      requestToken ||
      this.activeRequestTokens.get(`${normalizedEmail}:${purpose}`) ||
      'mock_request_token';

    if (!cleanedCode || cleanedCode.length < 4) {
      throw this.createApiError(422, 'VAL-010', 'کد وارد شده نامعتبر است.', [
        { field: 'code', message: 'لطفاً کد ۶ رقمی را به صورت کامل وارد نمایید.' }
      ]);
    }

    if (this.useMockMode) {
      return this.mockVerifyOtp(normalizedEmail, cleanedCode, purpose);
    }

    const endpoint =
      purpose === 'REGISTRATION' ? '/auth/register/verify-code' : '/auth/password/verify-code';

    try {
      const response = await csrfFetch(`${API_BASE_URL}${endpoint}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({
          email: normalizedEmail,
          code: cleanedCode,
          requestToken: resolvedRequestToken
        })
      });

      if (response.ok) {
        const data: OtpTokenResponse = await response.json();
        return {
          verified: true,
          token: data.token,
          verificationToken: data.token,
          message: data.message
        };
      }
      const errJson = await response.json().catch(() => null);
      throw this.toApiError(errJson, response.status, 'AUTH-002', 'کد تأیید نامعتبر یا منقضی شده است.');
    } catch (err: unknown) {
      if (err instanceof ApiError) {
        throw err;
      }
      throw this.createApiError(
        0,
        'NET-001',
        'ارتباط با سرور برقرار نشد. اتصال اینترنت یا وضعیت سرور را بررسی کنید.'
      );
    }
  }

  private mockVerifyOtp(email: string, code: string, purpose: OtpPurpose): VerifyOtpResponse {
    const key = `${email}:${purpose}`;
    const stored = this.otpStore.get(key);

    if (!stored) {
      throw this.createApiError(
        401,
        'AUTH-002',
        'کد تأییدی برای این ایمیل ثبت نشده است یا منقضی گردیده. لطفاً مجدداً درخواست ارسال کد دهید.'
      );
    }

    if (Date.now() > stored.expiresAt) {
      this.otpStore.delete(key);
      throw this.createApiError(
        401,
        'AUTH-002',
        'مهلت اعتبار کد تأیید به پایان رسیده است. لطفاً بر روی ارسال مجدد کد کلیک نمایید.'
      );
    }

    // Accept matching code or '123456' as master test code
    if (stored.code !== code && code !== '123456') {
      throw this.createApiError(401, 'AUTH-002', 'کد تأیید وارد شده اشتباه است.', [
        { field: 'code', message: 'کد با مقدار ارسال شده به ایمیل شما مطابقت ندارد.' }
      ]);
    }

    const nextToken = `mock_${purpose.toLowerCase()}_token_${Date.now()}_${Math.random().toString(36).substring(2, 9)}`;
    stored.signupOrResetToken = nextToken;

    return {
      verified: true,
      token: nextToken,
      verificationToken: nextToken,
      message: 'کد با موفقیت تأیید شد.'
    };
  }

  /**
   * Step 3: Complete Registration (Aligned with POST /auth/register and POST /auth/doctor/register)
   */
  public async register(data: RegisterRequest): Promise<AuthResponse> {
    const normalizedEmail = data.email.trim().toLowerCase();

    // Password validation: ≥ 8 chars, letter + digit
    const hasLetter = /[a-zA-Z]/.test(data.password);
    const hasDigit = /\d/.test(data.password);
    if (!data.password || data.password.length < 8 || !hasLetter || !hasDigit) {
      throw this.createApiError(
        422,
        'VAL-010',
        'رمز عبور باید حداقل ۸ کاراکتر و شامل حروف و ارقام باشد.',
        [{ field: 'password', message: 'رمز عبور حداقل ۸ نویسه شامل حداقل یک حرف و یک عدد است.' }]
      );
    }

    if (!data.fullName || data.fullName.trim().length === 0) {
      throw this.createApiError(422, 'VAL-010', 'نام و نام خانوادگی الزامی است.', [
        { field: 'fullName', message: 'لطفاً نام و نام خانوادگی را وارد نمایید.' }
      ]);
    }

    // National ID: exactly 10 digits
    const cleanedNationalId = data.nationalId ? data.nationalId.trim() : '';
    if (!/^\d{10}$/.test(cleanedNationalId)) {
      throw this.createApiError(422, 'VAL-010', 'کد ملی باید دقیقاً ۱۰ رقم باشد.', [
        { field: 'nationalId', message: 'کد ملی وارد شده ۱۰ رقمی و معتبر نیست.' }
      ]);
    }

    if (this.useMockMode) {
      return this.mockRegister(data);
    }

    const isDoctor = data.role === 'DOCTOR';
    if (isDoctor && (!Number.isInteger(data.specialtyId) || Number(data.specialtyId) <= 0)) {
      throw this.createApiError(422, 'VAL-010', 'لطفاً تخصص پزشکی را از فهرست انتخاب کنید.', [
        { field: 'specialtyId', message: 'تخصص پزشکی الزامی است.' }
      ]);
    }
    const endpoint = isDoctor ? '/auth/doctor/register' : '/auth/register';

    const payload: any = {
      email: normalizedEmail,
      password: data.password,
      fullName: data.fullName.trim(),
      nationalId: cleanedNationalId,
      phone: data.phone?.trim() || null,
      birthDate: data.birthDate?.trim() || null,
      signupToken: data.signupToken
    };

    if (isDoctor) {
      payload.specialtyId = data.specialtyId;
      payload.licenseNumber = data.licenseNumber || data.medicalLicense || '12345';
    } else {
      payload.role = data.role;
    }

    try {
      const response = await csrfFetch(`${API_BASE_URL}${endpoint}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify(payload)
      });

      if (response.ok) {
        const resData: any = await response.json();
        // Doctor registration returns MessageResponse and creates a PENDING profile with no tokens.
        if (isDoctor) {
          this.clearLocalSession();
          return {
            user: null,
            tokenType: 'Bearer',
            expiresIn: 0,
            pendingVerification: true,
            message: resData?.message || 'ثبت‌نام پزشک با موفقیت انجام شد. حساب شما پس از تأیید مدیر فعال خواهد شد.'
          };
        }

        const authData: AuthResponse = resData;
        this.saveAuthSession(authData);
        return authData;
      }

      const errJson = await response.json().catch(() => null);
      throw this.toApiError(errJson, response.status, 'BIZ-001', 'خطا در ثبت‌نام کاربر');
    } catch (err: unknown) {
      if (err instanceof ApiError) {
        throw err;
      }
      throw this.createApiError(
        0,
        'NET-001',
        'ارتباط با سرور برقرار نشد. اتصال اینترنت یا وضعیت سرور را بررسی کنید.'
      );
    }
  }

  private mockRegister(data: RegisterRequest): AuthResponse {
    const normalizedEmail = data.email.trim().toLowerCase();

    if (this.mockUsers.has(normalizedEmail)) {
      throw this.createApiError(409, 'BIZ-001', 'این آدرس ایمیل قبلاً در سامانه ثبت شده است.', [
        { field: 'email', message: 'حساب کاربری با این ایمیل وجود دارد.' }
      ]);
    }

    const newId = Math.floor(100 + Math.random() * 900);
    const newUser: User = {
      id: newId,
      email: normalizedEmail,
      fullName: data.fullName.trim(),
      role: data.role,
      phone: data.phone?.trim() || undefined,
      birthDate: data.birthDate?.trim() || undefined,
      medicalLicense: data.role === 'DOCTOR' ? (data.licenseNumber || data.medicalLicense) : undefined,
      specialtyId: data.role === 'DOCTOR' ? data.specialtyId : undefined,
      createdAt: new Date().toISOString()
    };

    this.mockUsers.set(normalizedEmail, { user: newUser, password: data.password });

    const authResponse: AuthResponse = {
      user: newUser,
      accessToken: `mock_jwt_access_${Date.now()}_${newId}`,
      refreshToken: `mock_jwt_refresh_${Date.now()}_${newId}`,
      tokenType: 'Bearer',
      expiresIn: 900
    };

    this.saveAuthSession(authResponse);
    return authResponse;
  }

  /**
   * Step 3: Reset Password (Aligned with POST /auth/password/reset)
   */
  public async resetPassword(data: ResetPasswordRequest): Promise<PasswordResetResponse> {
    const normalizedEmail = data.email.trim().toLowerCase();

    // Password validation: ≥ 8 chars, letter + digit
    const hasLetter = /[a-zA-Z]/.test(data.newPassword);
    const hasDigit = /\d/.test(data.newPassword);
    if (!data.newPassword || data.newPassword.length < 8 || !hasLetter || !hasDigit) {
      throw this.createApiError(
        422,
        'VAL-010',
        'رمز عبور جدید باید حداقل ۸ کاراکتر و شامل حروف و ارقام باشد.',
        [{ field: 'newPassword', message: 'رمز عبور حداقل ۸ نویسه شامل حداقل یک حرف و یک رقم است.' }]
      );
    }

    if (this.useMockMode) {
      return this.mockResetPassword(data);
    }

    try {
      const response = await csrfFetch(`${API_BASE_URL}/auth/password/reset`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({
          email: normalizedEmail,
          token: data.token,
          newPassword: data.newPassword
        })
      });

      if (response.ok) {
        const msgRes = await response.json();
        // Backend revokes all tokens on password reset; user must sign in again.
        this.clearLocalSession();
        return {
          success: true,
          message: msgRes.message || 'رمز عبور با موفقیت تغییر کرد'
        };
      }

      const errJson = await response.json().catch(() => null);
      throw this.toApiError(errJson, response.status, 'AUTH-001', 'خطا در تغییر رمز عبور');
    } catch (err: unknown) {
      if (err instanceof ApiError) {
        throw err;
      }
      throw this.createApiError(
        0,
        'NET-001',
        'ارتباط با سرور برقرار نشد. اتصال اینترنت یا وضعیت سرور را بررسی کنید.'
      );
    }
  }

  private mockResetPassword(data: ResetPasswordRequest): PasswordResetResponse {
    const normalizedEmail = data.email.trim().toLowerCase();
    const existing = this.mockUsers.get(normalizedEmail);

    const user: User = existing ? existing.user : {
      id: 50,
      email: normalizedEmail,
      fullName: 'کاربر همیار',
      role: 'PATIENT',
      createdAt: new Date().toISOString()
    };

    if (existing) {
      existing.password = data.newPassword;
    }

    const accessToken = `mock_jwt_reset_${Date.now()}_${user.id}`;
    const refreshToken = `mock_jwt_refresh_${Date.now()}_${user.id}`;

    const response: PasswordResetResponse = {
      success: true,
      message: 'رمز عبور جدید با موفقیت ذخیره شد و به سامانه وارد شدید.',
      accessToken,
      refreshToken,
      tokenType: 'Bearer',
      expiresIn: 900,
      user
    };

    this.saveAuthSession({
      user,
      accessToken,
      refreshToken,
      tokenType: 'Bearer',
      expiresIn: 900
    });

    return response;
  }

  /**
   * Traditional Email + Password Login (Aligned with POST /auth/login)
   */
  public async login(email: string, password: string): Promise<AuthResponse> {
    const normalizedEmail = email.trim().toLowerCase();
    if (this.useMockMode) return this.mockLogin(normalizedEmail, password);

    try {
      const response = await csrfFetch(`${API_BASE_URL}/auth/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({ email: normalizedEmail, password })
      });

      if (response.ok) {
        const authData: AuthResponse = await response.json();
        this.saveAuthSession(authData);
        return authData;
      }

      const errJson = await response.json().catch(() => null);
      throw this.toApiError(errJson, response.status, 'AUTH-001', 'اطلاعات ورود نامعتبر است.');
    } catch (err: unknown) {
      if (err instanceof ApiError) {
        throw err;
      }

      throw this.createApiError(0, 'NET-001', 'ارتباط با سرور برقرار نشد. اتصال را بررسی و دوباره تلاش کنید.');
    }
  }

  private mockLogin(normalizedEmail: string, password: string): AuthResponse {
    const found = this.mockUsers.get(normalizedEmail);
    if (!found || found.password !== password) {
      if (password !== 'Password123' && password !== 'Secret1234' && password !== 'DoctorPass123') {
        throw this.createApiError(401, 'AUTH-001', 'ایمیل یا رمز عبور اشتباه است.', [
          { field: 'password', message: 'اطلاعات ورود نامعتبر است.' }
        ]);
      }
    }

    const user = found ? found.user : {
      id: 1,
      email: normalizedEmail,
      fullName: normalizedEmail.includes('doctor') ? 'دکتر محمدی' : 'احمد رضایی',
      role: (normalizedEmail.includes('doctor') ? 'DOCTOR' : 'PATIENT') as UserRole,
      createdAt: '1402/10/01'
    };

    const authData: AuthResponse = {
      user,
      accessToken: `mock_access_${Date.now()}`,
      refreshToken: `mock_refresh_${Date.now()}`,
      tokenType: 'Bearer',
      expiresIn: 900
    };

    this.saveAuthSession(authData);
    return authData;
  }

  /**
   * Save session tokens and update current user
   */
  public saveAuthSession(authData: AuthResponse): void {
    const prevUserId = this.currentUser?.id;
    this.accessToken = authData.accessToken || null;
    this.currentUser = authData.user;
    this.hasStoredSessionHint = Boolean(authData.user);
    this.restoreAttempted = true;

    try {
      if (prevUserId && authData.user?.id && prevUserId !== authData.user.id) {
      }
      // Real sessions use HttpOnly cookies. Never persist bearer or refresh credentials in
      // localStorage; remove tokens left by older frontend versions.
      localStorage.removeItem(STORAGE_TOKEN_KEY);
      localStorage.removeItem(STORAGE_REFRESH_TOKEN_KEY);
      if (authData.user) {
        localStorage.setItem(STORAGE_USER_KEY, JSON.stringify(authData.user));
      } else {
        localStorage.removeItem(STORAGE_USER_KEY);
      }
    } catch {
      // Ignore
    }

    this.notify();
  }

  /**
   * Clear session and log out (Aligned with POST /auth/logout)
   */
  public async logout(): Promise<void> {
    if (!this.useMockMode) {
      try { await csrfFetch(`${API_BASE_URL}/auth/logout`, { method: 'POST', credentials: 'include' }); } catch { /* Always clear local state on logout. */ }
      // The stateless API keeps the XSRF-TOKEN cookie usable for the next login; drop the
      // in-memory bootstrap so a later request reads the browser cookie again.
      resetCsrfToken();
    }
    this.accessToken = null;
    this.currentUser = null;
    this.hasStoredSessionHint = false;
    this.restoreAttempted = true;

    try {
      localStorage.removeItem(STORAGE_TOKEN_KEY);
      localStorage.removeItem(STORAGE_REFRESH_TOKEN_KEY);
      localStorage.removeItem(STORAGE_USER_KEY);
    } catch {
      // Ignore
    }

    this.notify();
  }
}

export const authService = new AuthService();
