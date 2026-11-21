import React, { useState } from 'react';
import { WireframeButton, WireframeInput } from '../../../components/common';
import { UserRole } from '../../../types/auth';

interface EmailInputStepProps {
  initialEmail: string;
  initialRole?: UserRole;
  allowRoleSelection?: boolean;
  onSubmit: (email: string, role?: UserRole) => Promise<void>;
  onNavigateLogin?: () => void;
  isLoading: boolean;
  errorMessage?: string;
  subtitle?: string;
  submitButtonText?: string;
}

export default function EmailInputStep({
  initialEmail,
  initialRole = 'PATIENT',
  allowRoleSelection = false,
  onSubmit,
  onNavigateLogin,
  isLoading,
  errorMessage,
  subtitle = 'کد تأیید ۶ رقمی به این آدرس ایمیل ارسال خواهد شد.',
  submitButtonText = 'ارسال کد تأیید به ایمیل'
}: EmailInputStepProps) {
  const [email, setEmail] = useState<string>(initialEmail);
  const [role, setRole] = useState<UserRole>(initialRole);
  const [emailError, setEmailError] = useState<string>('');

  const validateEmail = (val: string): boolean => {
    const trimmed = val.trim();
    if (!trimmed) {
      setEmailError('وارد کردن آدرس ایمیل الزامی است.');
      return false;
    }
    const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
    if (!emailRegex.test(trimmed)) {
      setEmailError('فرمت آدرس ایمیل نامعتبر است (مثال: name@example.com).');
      return false;
    }
    setEmailError('');
    return true;
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!validateEmail(email)) {
      return;
    }
    await onSubmit(email.trim(), allowRoleSelection ? role : undefined);
  };

  return (
    <form onSubmit={handleSubmit} noValidate>
      {/* Role Selection if applicable */}
      {allowRoleSelection && (
        <div style={{ marginBottom: '18px' }}>
          <label className="wf-label" style={{ marginBottom: '6px' }}>
            نوع حساب کاربری:
          </label>
          <div className="wf-grid-2" style={{ gap: '8px' }}>
            <button
              type="button"
              onClick={() => setRole('PATIENT')}
              style={{
                border: role === 'PATIENT' ? '2px solid #18181b' : '1px solid var(--color-border)',
                backgroundColor: role === 'PATIENT' ? '#e4e4e7' : '#ffffff',
                padding: '10px',
                fontWeight: role === 'PATIENT' ? 'bold' : 'normal',
                borderRadius: 'var(--border-radius)',
                cursor: 'pointer',
                fontSize: 'var(--font-size-sm)'
              }}
            >
              بیمار / کاربر سلامت
            </button>
            <button
              type="button"
              onClick={() => setRole('DOCTOR')}
              style={{
                border: role === 'DOCTOR' ? '2px solid #18181b' : '1px solid var(--color-border)',
                backgroundColor: role === 'DOCTOR' ? '#e4e4e7' : '#ffffff',
                padding: '10px',
                fontWeight: role === 'DOCTOR' ? 'bold' : 'normal',
                borderRadius: 'var(--border-radius)',
                cursor: 'pointer',
                fontSize: 'var(--font-size-sm)'
              }}
            >
              پزشک متخصص
            </button>
          </div>
        </div>
      )}

      {/* Email Input */}
      <WireframeInput
        label="آدرس ایمیل"
        name="email"
        type="email"
        value={email}
        onChange={(e) => {
          setEmail(e.target.value);
          if (emailError) validateEmail(e.target.value);
        }}
        onBlur={() => validateEmail(email)}
        placeholder="example@mail.com"
        hint={subtitle}
        error={emailError}
        required
        disabled={isLoading}
      />

      {/* Global Error Banner */}
      {errorMessage && (
        <div
          role="alert"
          style={{
            padding: '10px 14px',
            backgroundColor: '#fee2e2',
            border: '1px solid #ef4444',
            borderRadius: 'var(--border-radius)',
            color: '#b91c1c',
            fontSize: 'var(--font-size-sm)',
            marginBottom: '16px',
            lineHeight: 1.5
          }}
        >
          {errorMessage}
        </div>
      )}

      {/* Submit Button */}
      <WireframeButton
        type="submit"
        variant="primary"
        size="lg"
        fullWidth
        disabled={isLoading}
        style={{ marginTop: '8px' }}
      >
        {isLoading ? 'در حال ارسال کد تأیید...' : submitButtonText}
      </WireframeButton>

      {/* Navigation Link to Login */}
      {onNavigateLogin && (
        <div
          style={{
            marginTop: '20px',
            paddingTop: '16px',
            borderTop: '1px solid var(--color-border-light)',
            textAlign: 'center',
            fontSize: 'var(--font-size-base)'
          }}
        >
          <span>قبلاً حساب کاربری داشته‌اید؟ </span>
          <a
            onClick={onNavigateLogin}
            style={{ fontWeight: 'bold', cursor: 'pointer' }}
          >
            ورود به حساب کاربری
          </a>
        </div>
      )}
    </form>
  );
}
