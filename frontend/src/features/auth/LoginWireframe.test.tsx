import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import LoginWireframe from './LoginWireframe';
import { authService } from '../../services/authService';

describe('LoginWireframe & SMS Decontamination Check', () => {
  const onNavigateMock = vi.fn();
  const onRoleChangeMock = vi.fn();

  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
    authService.setMockMode(true);
    authService.logout();
  });

  it('contains zero SMS-related OTP inputs or messages', () => {
    const { container } = render(<LoginWireframe onNavigate={onNavigateMock} onRoleChange={onRoleChangeMock} />);

    const htmlContent = container.innerHTML;
    // Check for absence of SMS terms
    expect(htmlContent).not.toContain('پیامک');
    expect(htmlContent).not.toContain('SMS');
    expect(htmlContent).not.toContain('پیامکی');
    expect(htmlContent).not.toContain('کد تأیید پیامک‌شده');
    expect(htmlContent).not.toContain('ارسال کد صوتی تلفنی');
  });

  it('renders email, password and action links', () => {
    render(<LoginWireframe onNavigate={onNavigateMock} onRoleChange={onRoleChangeMock} />);

    expect(screen.getByLabelText(/آدرس ایمیل/)).toBeDefined();
    expect(screen.getByLabelText(/رمز عبور/)).toBeDefined();
    expect(screen.getByText('ورود به سامانه')).toBeDefined();
    expect(screen.getByText('فراموشی رمز عبور؟ (بازیابی با ایمیل)')).toBeDefined();
    expect(screen.getByText('ثبت‌نام ۳ مرحله‌ای با ایمیل')).toBeDefined();
  });

  it('navigates to reset-password and register screens when links are clicked', () => {
    render(<LoginWireframe onNavigate={onNavigateMock} onRoleChange={onRoleChangeMock} />);

    fireEvent.click(screen.getByText('فراموشی رمز عبور؟ (بازیابی با ایمیل)'));
    expect(onNavigateMock).toHaveBeenCalledWith('reset-password');

    fireEvent.click(screen.getByText('ثبت‌نام ۳ مرحله‌ای با ایمیل'));
    expect(onNavigateMock).toHaveBeenCalledWith('register');
  });

  it('successfully logs in with email and password and navigates to dashboard', async () => {
    render(<LoginWireframe onNavigate={onNavigateMock} onRoleChange={onRoleChangeMock} />);

    const emailInput = screen.getByLabelText(/آدرس ایمیل/);
    const passInput = screen.getByLabelText(/رمز عبور/);

    fireEvent.change(emailInput, { target: { value: 'patient@hamyar.ir' } });
    fireEvent.change(passInput, { target: { value: 'Password123' } });

    fireEvent.click(screen.getByText('ورود به سامانه'));

    await waitFor(() => {
      expect(onNavigateMock).toHaveBeenCalledWith('patient-dashboard');
    });

    expect(authService.isAuthenticated()).toBe(true);
  });
});
