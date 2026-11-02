import React, { useState } from 'react';
import {
  WireframeCard,
  WireframeButton,
  WireframeInput
} from '../../components/common';

/**
 * B1-09: D. Login Page Wireframe
 * Features:
 * - Mobile number or username field
 * - Password or verification method placeholder (supports SMS OTP tab)
 * - Login action
 * - Link to registration
 * - Role selector preview (patient vs doctor)
 */
export default function LoginWireframe({ onNavigate, onRoleChange }) {
  const [authMethod, setAuthMethod] = useState('otp'); // 'otp' or 'password'
  const [identifier, setIdentifier] = useState('09123456789');
  const [password, setPassword] = useState('');
  const [otpCode, setOtpCode] = useState('4821');
  const [selectedRole, setSelectedRole] = useState('patient');

  const handleLogin = (e) => {
    e.preventDefault();
    if (onRoleChange) onRoleChange(selectedRole);
    if (selectedRole === 'doctor') {
      onNavigate('doctor-dashboard');
    } else {
      onNavigate('patient-dashboard');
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
          {/* Role Choice for Prototype Demo */}
          <div style={{ marginBottom: '16px' }}>
            <label className="wf-label" style={{ marginBottom: '6px' }}>
              ورود به عنوان:
            </label>
            <div className="wf-grid-2">
              <button
                type="button"
                onClick={() => setSelectedRole('patient')}
                style={{
                  border: selectedRole === 'patient' ? '2px solid #18181b' : '1px solid var(--color-border)',
                  backgroundColor: selectedRole === 'patient' ? '#e4e4e7' : '#ffffff',
                  padding: '12px',
                  fontWeight: selectedRole === 'patient' ? 'bold' : 'normal',
                  borderRadius: 'var(--border-radius)',
                  cursor: 'pointer'
                }}
              >
                بیمار / کاربر عادی
              </button>
              <button
                type="button"
                onClick={() => setSelectedRole('doctor')}
                style={{
                  border: selectedRole === 'doctor' ? '2px solid #18181b' : '1px solid var(--color-border)',
                  backgroundColor: selectedRole === 'doctor' ? '#e4e4e7' : '#ffffff',
                  padding: '12px',
                  fontWeight: selectedRole === 'doctor' ? 'bold' : 'normal',
                  borderRadius: 'var(--border-radius)',
                  cursor: 'pointer'
                }}
              >
                پزشک متخصص
              </button>
            </div>
          </div>

          {/* Identifier Input */}
          <WireframeInput
            label="شماره تلفن همراه یا نام کاربری"
            name="identifier"
            type="text"
            value={identifier}
            onChange={(e) => setIdentifier(e.target.value)}
            placeholder="مثال: ۰۹۱۲۳۴۵۶۷۸۹ یا نام کاربری"
            hint="شماره همراهی که هنگام ثبت‌نام وارد نموده‌اید"
            required
          />

          {/* Verification Method Toggle */}
          <div style={{ marginBottom: '16px' }}>
            <div style={{ display: 'flex', gap: '8px', borderBottom: '1px solid var(--color-border-light)', paddingBottom: '8px' }}>
              <button
                type="button"
                onClick={() => setAuthMethod('otp')}
                style={{
                  background: 'none',
                  border: 'none',
                  cursor: 'pointer',
                  fontWeight: authMethod === 'otp' ? 'bold' : 'normal',
                  textDecoration: authMethod === 'otp' ? 'underline' : 'none',
                  fontSize: 'var(--font-size-sm)'
                }}
              >
                کد یک‌بار مصرف پیامکی (ساده و امن)
              </button>
              <span>|</span>
              <button
                type="button"
                onClick={() => setAuthMethod('password')}
                style={{
                  background: 'none',
                  border: 'none',
                  cursor: 'pointer',
                  fontWeight: authMethod === 'password' ? 'bold' : 'normal',
                  textDecoration: authMethod === 'password' ? 'underline' : 'none',
                  fontSize: 'var(--font-size-sm)'
                }}
              >
                رمز عبور ثابت
              </button>
            </div>
          </div>

          {/* Password or OTP input placeholder */}
          {authMethod === 'otp' ? (
            <div>
              <WireframeInput
                label="کد تأیید پیامک‌شده"
                name="otp"
                type="text"
                value={otpCode}
                onChange={(e) => setOtpCode(e.target.value)}
                placeholder="کد ۴ یا ۶ رقمی پیامک‌شده"
                hint="کد ارسال‌شده به شماره همراه را وارد کنید"
                required
              />
              <div style={{ textAlign: 'left', marginBottom: '16px' }}>
                <a style={{ fontSize: 'var(--font-size-xs)' }}>ارسال مجدد کد (۱:۴۵)</a>
              </div>
            </div>
          ) : (
            <WireframeInput
              label="رمز عبور"
              name="password"
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="رمز عبور خود را وارد کنید"
              hint="حداقل ۸ کاراکتر"
              required
            />
          )}

          {/* Submit Action */}
          <WireframeButton
            type="submit"
            variant="primary"
            size="lg"
            fullWidth
            style={{ marginTop: '8px' }}
          >
            ورود به سامانه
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
              style={{ fontWeight: 'bold' }}
            >
              ثبت‌نام در سامانه همیار
            </a>
          </div>
        </form>
      </WireframeCard>

      <div className="wf-placeholder-box" style={{ fontSize: 'var(--font-size-xs)' }}>
        قابلیت ورود آسان برای سالمندان با ارسال کد صوتی تلفنی در دسترس است.
      </div>
    </div>
  );
}
