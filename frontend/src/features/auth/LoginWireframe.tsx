import React, { useState } from 'react';
import {
  WireframeCard,
  WireframeButton,
  WireframeInput
} from '../../components/common';
import { authService } from '../../services/authService';

interface LoginWireframeProps {
  onNavigate: (screenId: string) => void;
  onRoleChange?: (role: string) => void;
}

export default function LoginWireframe({ onNavigate, onRoleChange }: LoginWireframeProps) {
  const [email, setEmail] = useState<string>('patient@hamyar.ir');
  const [password, setPassword] = useState<string>('Password123');
  const [selectedRole, setSelectedRole] = useState<'patient' | 'doctor'>('patient');
  const [isLoading, setIsLoading] = useState<boolean>(false);
  const [loginError, setLoginError] = useState<string>('');

  const handleRoleSelect = (role: 'patient' | 'doctor') => {
    setSelectedRole(role);
    if (role === 'doctor') {
      setEmail('doctor@hamyar.ir');
      setPassword('DoctorPass123');
    } else {
      setEmail('patient@hamyar.ir');
      setPassword('Password123');
    }
  };

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsLoading(true);
    setLoginError('');

    try {
      const authData = await authService.login(email, password);
      const appRole = authData.user?.role === 'DOCTOR' ? 'doctor' : 'patient';

      if (onRoleChange) {
        onRoleChange(appRole);
      }

      if (appRole === 'doctor') {
        onNavigate('doctor-dashboard');
      } else {
        onNavigate('patient-dashboard');
      }
    } catch (err: any) {
      setLoginError(err?.message || 'ایمیل یا رمز عبور اشتباه است.');
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div
      style={{
        maxWidth: '500px',
        margin: '40px auto',
        padding: '0 16px',
        width: '100%'
      }}
      aria-label="صفحه ورود به سامانه"
    >
      {/* Brand Header */}
      <div style={{ textAlign: 'center', marginBottom: '24px' }}>
        <div
          className="wf-brand-logo"
          style={{ width: '64px', height: '64px', margin: '0 auto 12px', fontSize: '1.75rem' }}
        >
          [+]
        </div>
        <h1 style={{ fontSize: 'var(--font-size-2xl)', fontWeight: '800' }}>
          ورود به همیار سلامت
        </h1>
        <p style={{ fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
          دستیار هوشمند سلامت و نوبت‌دهی پزشکی
        </p>
      </div>

      <WireframeCard title="ورود به حساب کاربری" tag="احراز هویت">
        <form onSubmit={handleLogin}>
          {/* Quick Role Choice for Prototype Demo */}
          <div style={{ marginBottom: '16px' }}>
            <label className="wf-label" style={{ marginBottom: '6px' }}>
              ورود سریع نمونه:
            </label>
            <div className="wf-grid-2" style={{ gap: '8px' }}>
              <button
                type="button"
                onClick={() => handleRoleSelect('patient')}
                style={{
                  border: selectedRole === 'patient' ? '2px solid #18181b' : '1px solid var(--color-border)',
                  backgroundColor: selectedRole === 'patient' ? '#e4e4e7' : '#ffffff',
                  padding: '10px',
                  fontWeight: selectedRole === 'patient' ? 'bold' : 'normal',
                  borderRadius: 'var(--border-radius)',
                  cursor: 'pointer',
                  fontSize: 'var(--font-size-sm)'
                }}
              >
                بیمار / کاربر عادی
              </button>
              <button
                type="button"
                onClick={() => handleRoleSelect('doctor')}
                style={{
                  border: selectedRole === 'doctor' ? '2px solid #18181b' : '1px solid var(--color-border)',
                  backgroundColor: selectedRole === 'doctor' ? '#e4e4e7' : '#ffffff',
                  padding: '10px',
                  fontWeight: selectedRole === 'doctor' ? 'bold' : 'normal',
                  borderRadius: 'var(--border-radius)',
                  cursor: 'pointer',
                  fontSize: 'var(--font-size-sm)'
                }}
              >
                پزشک متخصص
              </button>
            </div>
          </div>

          {/* Email Input */}
          <WireframeInput
            label="آدرس ایمیل"
            name="email"
            type="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="example@mail.com"
            hint="ایمیل ثبت‌شده در سامانه"
            required
            disabled={isLoading}
          />

          {/* Password Input */}
          <WireframeInput
            label="رمز عبور"
            name="password"
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="رمز عبور خود را وارد کنید"
            hint="حداقل ۸ کاراکتر"
            required
            disabled={isLoading}
          />

          {/* Forgot Password Link */}
          <div style={{ textAlign: 'left', marginBottom: '16px', marginTop: '-8px' }}>
            <a
              onClick={() => onNavigate('reset-password')}
              style={{
                fontSize: 'var(--font-size-sm)',
                color: '#2563eb',
                textDecoration: 'underline',
                cursor: 'pointer',
                fontWeight: '600'
              }}
            >
              فراموشی رمز عبور؟ (بازیابی با ایمیل)
            </a>
          </div>

          {/* Global Error Banner */}
          {loginError && (
            <div
              role="alert"
              style={{
                padding: '10px 14px',
                backgroundColor: '#fee2e2',
                border: '1px solid #ef4444',
                borderRadius: 'var(--border-radius)',
                color: '#b91c1c',
                fontSize: 'var(--font-size-sm)',
                marginBottom: '16px'
              }}
            >
              {loginError}
            </div>
          )}

          {/* Submit Action */}
          <WireframeButton
            type="submit"
            variant="primary"
            size="lg"
            fullWidth
            disabled={isLoading}
            style={{ marginTop: '4px' }}
          >
            {isLoading ? 'در حال ورود...' : 'ورود به سامانه'}
          </WireframeButton>

          {/* Navigation to Registration */}
          <div
            style={{
              marginTop: '20px',
              paddingTop: '16px',
              borderTop: '1px solid var(--color-border-light)',
              textAlign: 'center',
              fontSize: 'var(--font-size-base)'
            }}
          >
            <span>حساب کاربری ندارید؟ </span>
            <a
              onClick={() => onNavigate('register')}
              style={{ fontWeight: 'bold', cursor: 'pointer' }}
            >
              ثبت‌نام ۳ مرحله‌ای با ایمیل
            </a>
          </div>
        </form>
      </WireframeCard>
    </div>
  );
}
