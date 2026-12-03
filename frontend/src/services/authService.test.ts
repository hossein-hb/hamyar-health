import { describe, it, expect, beforeEach } from 'vitest';
import { authService } from './authService';

describe('AuthService & Email OTP Flows', () => {
  beforeEach(() => {
    try {
      if (typeof window !== 'undefined' && window.localStorage) {
        window.localStorage.clear();
      }
    } catch {
      // ignore
    }
    authService.setMockMode(true);
    authService.logout();
  });

  describe('Step 1: Email OTP Sending', () => {
    it('rejects invalid email formats with 422 VAL-010', async () => {
      await expect(authService.sendOtp('invalid-email', 'REGISTRATION')).rejects.toMatchObject({
        status: 422,
        code: 'VAL-010'
      });
    });

    it('rejects empty email with 422 VAL-010', async () => {
      await expect(authService.sendOtp('', 'REGISTRATION')).rejects.toMatchObject({
        status: 422,
        code: 'VAL-010'
      });
    });

    it('successfully generates and sends 6-digit OTP for valid email', async () => {
      const email = 'newuser@hamyar.ir';
      const res = await authService.sendOtp(email, 'REGISTRATION');
      expect(res.success).toBe(true);
      expect(res.expiresIn).toBe(120);

      const generatedCode = authService.getLastGeneratedOtp(email, 'REGISTRATION');
      expect(generatedCode).toBeDefined();
      expect(generatedCode?.length).toBe(6);
    });

    it('rejects registration OTP if email already exists with 409 BIZ-001', async () => {
      await expect(authService.sendOtp('patient@hamyar.ir', 'REGISTRATION')).rejects.toMatchObject({
        status: 409,
        code: 'BIZ-001'
      });
    });

    it('allows password reset OTP for registered user', async () => {
      const res = await authService.sendOtp('patient@hamyar.ir', 'PASSWORD_RESET');
      expect(res.success).toBe(true);
      expect(res.expiresIn).toBe(120);

      const code = authService.getLastGeneratedOtp('patient@hamyar.ir', 'PASSWORD_RESET');
      expect(code).toBeDefined();
    });
  });

  describe('Step 2: OTP Verification', () => {
    it('rejects empty or short OTP codes with 422 VAL-010', async () => {
      await expect(authService.verifyOtp('test@hamyar.ir', '12', 'REGISTRATION')).rejects.toMatchObject({
        status: 422,
        code: 'VAL-010'
      });
    });

    it('rejects incorrect OTP code with 401 AUTH-002', async () => {
      const email = 'user2@hamyar.ir';
      await authService.sendOtp(email, 'REGISTRATION');

      await expect(authService.verifyOtp(email, '999999', 'REGISTRATION')).rejects.toMatchObject({
        status: 401,
        code: 'AUTH-002'
      });
    });

    it('verifies correctly with matching OTP code and returns verificationToken', async () => {
      const email = 'user3@hamyar.ir';
      await authService.sendOtp(email, 'REGISTRATION');
      const code = authService.getLastGeneratedOtp(email, 'REGISTRATION')!;

      const verifyRes = await authService.verifyOtp(email, code, 'REGISTRATION');
      expect(verifyRes.verified).toBe(true);
      expect(verifyRes.verificationToken).toBeDefined();
    });
  });

  describe('Step 3: Registration and Auto-Login', () => {
    it('rejects weak password without numbers or letters', async () => {
      await expect(
        authService.register({
          email: 'valid@hamyar.ir',
          password: 'onlyletters',
          fullName: 'کاربر تست',
          nationalId: '1234567890',
          role: 'PATIENT',
          signupToken: 'mock_signup_token'
        })
      ).rejects.toMatchObject({
        status: 422,
        code: 'VAL-010'
      });
    });

    it('rejects nationalId that is not 10 digits', async () => {
      await expect(
        authService.register({
          email: 'valid@hamyar.ir',
          password: 'Password123',
          fullName: 'کاربر تست',
          nationalId: '12345',
          role: 'PATIENT',
          signupToken: 'mock_signup_token'
        })
      ).rejects.toMatchObject({
        status: 422,
        code: 'VAL-010'
      });
    });

    it('completes registration, stores access token and logs user in', async () => {
      const email = 'brandnew@hamyar.ir';
      const registerRes = await authService.register({
        email,
        password: 'Password123',
        fullName: 'رضا علوی',
        nationalId: '0019876543',
        role: 'PATIENT',
        phone: '09121112233',
        signupToken: 'mock_signup_token'
      });

      expect(registerRes.user?.email).toBe(email);
      expect(registerRes.accessToken).toBeDefined();
      expect(authService.isAuthenticated()).toBe(true);
      expect(authService.getAccessToken()).toBe(registerRes.accessToken);
      expect(authService.getCurrentUser()?.fullName).toBe('رضا علوی');
    });
  });

  describe('Step 3: Password Reset and Auto-Authentication', () => {
    it('resets password and returns tokens', async () => {
      const email = 'patient@hamyar.ir';
      await authService.sendOtp(email, 'PASSWORD_RESET');
      const code = authService.getLastGeneratedOtp(email, 'PASSWORD_RESET')!;

      const resetRes = await authService.resetPassword({
        email,
        token: 'mock_reset_token',
        otp: code,
        newPassword: 'BrandNewPassword123'
      });

      expect(resetRes.success).toBe(true);
      expect(resetRes.accessToken).toBeDefined();
      expect(authService.isAuthenticated()).toBe(true);
    });
  });
});
