import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import RegisterWireframe from './RegisterWireframe';
import { authService } from '../../services/authService';

describe('RegisterWireframe 3-Step Flow', () => {
  const onNavigateMock = vi.fn();
  const onRoleChangeMock = vi.fn();

  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
    authService.setMockMode(true);
    authService.logout();
  });

  it('renders Step 1 (Email Input) by default', () => {
    render(<RegisterWireframe onNavigate={onNavigateMock} onRoleChange={onRoleChangeMock} />);

    expect(screen.getByText('ثبت‌نام در همیار سلامت')).toBeDefined();
    expect(screen.getByLabelText(/آدرس ایمیل/)).toBeDefined();
    expect(screen.getByText('ارسال کد تأیید به ایمیل و ادامه')).toBeDefined();
    expect(screen.getByText('بیمار / کاربر سلامت')).toBeDefined();
    expect(screen.getByText('پزشک متخصص')).toBeDefined();
  });

  it('validates email input on submission', async () => {
    render(<RegisterWireframe onNavigate={onNavigateMock} onRoleChange={onRoleChangeMock} />);

    const submitBtn = screen.getByText('ارسال کد تأیید به ایمیل و ادامه');
    fireEvent.click(submitBtn);

    expect(await screen.findByText(/وارد کردن آدرس ایمیل الزامی است/)).toBeDefined();

    const emailInput = screen.getByLabelText(/آدرس ایمیل/);
    fireEvent.change(emailInput, { target: { value: 'invalid-email' } });
    fireEvent.click(submitBtn);

    expect(await screen.findByText(/فرمت آدرس ایمیل نامعتبر است/)).toBeDefined();
  });

  it('transitions to Step 2 upon requesting OTP and allows going back to edit email', async () => {
    render(<RegisterWireframe onNavigate={onNavigateMock} onRoleChange={onRoleChangeMock} />);

    const emailInput = screen.getByLabelText(/آدرس ایمیل/);
    fireEvent.change(emailInput, { target: { value: 'user@hamyar.ir' } });

    const submitBtn = screen.getByText('ارسال کد تأیید به ایمیل و ادامه');
    fireEvent.click(submitBtn);

    // Step 2 should display
    expect(await screen.findByText(/کد تأیید ایمیل/)).toBeDefined();
    expect(screen.getByText('user@hamyar.ir')).toBeDefined();
    expect(screen.getByText('ویرایش ایمیل')).toBeDefined();
    expect(screen.getByText('تأیید و ادامه')).toBeDefined();

    // Clicking "ویرایش ایمیل" returns to Step 1
    const editEmailBtn = screen.getByText('ویرایش ایمیل');
    fireEvent.click(editEmailBtn);

    expect(await screen.findByText('ارسال کد تأیید به ایمیل و ادامه')).toBeDefined();
    expect((screen.getByLabelText(/آدرس ایمیل/) as HTMLInputElement).value).toBe('user@hamyar.ir');
  });

  it('completes the entire 3-step registration flow and logs the user in', async () => {
    render(<RegisterWireframe onNavigate={onNavigateMock} onRoleChange={onRoleChangeMock} />);

    // --- Step 1: Submit email ---
    const emailInput = screen.getByLabelText(/آدرس ایمیل/);
    fireEvent.change(emailInput, { target: { value: 'newflowuser@hamyar.ir' } });
    fireEvent.click(screen.getByText('ارسال کد تأیید به ایمیل و ادامه'));

    // Wait for Step 2
    expect(await screen.findByText(/کد تأیید ایمیل/)).toBeDefined();

    // Get the generated OTP code from authService
    const generatedCode = authService.getLastGeneratedOtp('newflowuser@hamyar.ir', 'REGISTRATION')!;
    expect(generatedCode).toBeDefined();

    // --- Step 2: Enter OTP ---
    const otpInput = screen.getByLabelText(/کد تأیید ایمیل/);
    fireEvent.change(otpInput, { target: { value: generatedCode } });
    fireEvent.click(screen.getByText('تأیید و ادامه'));

    // Wait for Step 3: Complete Profile
    expect(await screen.findByText('تکمیل ثبت‌نام و ورود به سامانه')).toBeDefined();
    expect(screen.getByText(/ایمیل تأیید شده/)).toBeDefined();

    // --- Step 3: Fill Profile ---
    fireEvent.change(screen.getByLabelText(/نام و نام خانوادگی/), { target: { value: 'سارا احمدی' } });
    fireEvent.change(screen.getByLabelText(/کد ملی/), { target: { value: '1234567890' } });
    fireEvent.change(screen.getByLabelText(/^رمز عبور/), { target: { value: 'Password123' } });
    fireEvent.change(screen.getByLabelText(/تکرار رمز عبور/), { target: { value: 'Password123' } });

    fireEvent.click(screen.getByText('تکمیل ثبت‌نام و ورود به سامانه'));

    // Verify navigation and auth state
    await waitFor(() => {
      expect(onNavigateMock).toHaveBeenCalledWith('patient-dashboard');
    });

    expect(authService.isAuthenticated()).toBe(true);
    expect(authService.getCurrentUser()?.fullName).toBe('سارا احمدی');
    expect(authService.getAccessToken()).toBeDefined();
  });
});
