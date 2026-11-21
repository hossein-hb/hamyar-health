import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import PasswordResetWireframe from './PasswordResetWireframe';
import { authService } from '../../services/authService';

describe('PasswordResetWireframe 3-Step Flow', () => {
  const onNavigateMock = vi.fn();
  const onRoleChangeMock = vi.fn();

  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
    authService.logout();
  });

  it('renders Step 1 (Email Input) by default', () => {
    render(<PasswordResetWireframe onNavigate={onNavigateMock} onRoleChange={onRoleChangeMock} />);

    expect(screen.getByText('بازیابی رمز عبور')).toBeDefined();
    expect(screen.getByLabelText(/آدرس ایمیل/)).toBeDefined();
    expect(screen.getByText('ارسال کد بازیابی به ایمیل')).toBeDefined();
  });

  it('validates email format on submission', async () => {
    render(<PasswordResetWireframe onNavigate={onNavigateMock} onRoleChange={onRoleChangeMock} />);

    const submitBtn = screen.getByText('ارسال کد بازیابی به ایمیل');
    fireEvent.click(submitBtn);

    expect(await screen.findByText(/وارد کردن آدرس ایمیل الزامی است/)).toBeDefined();
  });

  it('transitions to Step 2, verifies OTP, and advances to Step 3 for new password', async () => {
    render(<PasswordResetWireframe onNavigate={onNavigateMock} onRoleChange={onRoleChangeMock} />);

    // --- Step 1 ---
    const emailInput = screen.getByLabelText(/آدرس ایمیل/);
    fireEvent.change(emailInput, { target: { value: 'patient@hamyar.ir' } });
    fireEvent.click(screen.getByText('ارسال کد بازیابی به ایمیل'));

    // --- Step 2 ---
    expect(await screen.findByText(/کد تأیید ایمیل/)).toBeDefined();
    expect(screen.getByText('patient@hamyar.ir')).toBeDefined();
    expect(screen.getByText('ویرایش ایمیل')).toBeDefined();

    // Get generated OTP code
    const otpCode = authService.getLastGeneratedOtp('patient@hamyar.ir', 'PASSWORD_RESET')!;
    expect(otpCode).toBeDefined();

    const otpInput = screen.getByLabelText(/کد تأیید ایمیل/);
    fireEvent.change(otpInput, { target: { value: otpCode } });
    fireEvent.click(screen.getByText('تأیید و ادامه'));

    // --- Step 3 ---
    expect(await screen.findByText('ذخیره رمز عبور جدید و ورود خودکار')).toBeDefined();
    expect(screen.getByText(/ایمیل احراز هویت شده/)).toBeDefined();

    fireEvent.change(screen.getByLabelText(/^رمز عبور جدید/), { target: { value: 'NewSuperPass123' } });
    fireEvent.change(screen.getByLabelText(/تکرار رمز عبور جدید/), { target: { value: 'NewSuperPass123' } });

    fireEvent.click(screen.getByText('ذخیره رمز عبور جدید و ورود خودکار'));

    await waitFor(() => {
      expect(onNavigateMock).toHaveBeenCalledWith('patient-dashboard');
    });

    expect(authService.isAuthenticated()).toBe(true);
  });
});
