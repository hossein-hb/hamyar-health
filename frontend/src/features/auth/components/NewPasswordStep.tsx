import React, { useState } from 'react';
import { WireframeButton, WireframeInput } from '../../../components/common';
import { PasswordResetRequest } from '../../../types/auth';

interface NewPasswordStepProps {
  email: string;
  otpCode: string;
  verificationToken?: string;
  onSubmit: (data: PasswordResetRequest) => Promise<void>;
  isLoading: boolean;
  errorMessage?: string;
}

export default function NewPasswordStep({
  email,
  otpCode,
  verificationToken,
  onSubmit,
  isLoading,
  errorMessage
}: NewPasswordStepProps) {
  const [newPassword, setNewPassword] = useState<string>('');
  const [confirmPassword, setConfirmPassword] = useState<string>('');
  const [errors, setErrors] = useState<Record<string, string>>({});

  const validate = (): boolean => {
    const newErrors: Record<string, string> = {};

    if (!newPassword) {
      newErrors.newPassword = 'وارد کردن رمز عبور جدید الزامی است.';
    } else if (newPassword.length < 8) {
      newErrors.newPassword = 'رمز عبور باید حداقل ۸ کاراکتر باشد.';
    } else if (!/[a-zA-Z]/.test(newPassword) || !/\d/.test(newPassword)) {
      newErrors.newPassword = 'رمز عبور باید شامل حداقل یک حرف انگلیسی و یک عدد باشد.';
    }

    if (!confirmPassword) {
      newErrors.confirmPassword = 'تکرار رمز عبور جدید الزامی است.';
    } else if (newPassword !== confirmPassword) {
      newErrors.confirmPassword = 'رمز عبور جدید و تکرار آن یکسان نیستند.';
    }

    setErrors(newErrors);
    return Object.keys(newErrors).length === 0;
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!validate()) return;

    await onSubmit({
      email,
      token: verificationToken || otpCode || 'mock_reset_token',
      otp: otpCode,
      newPassword
    });
  };

  return (
    <form onSubmit={handleSubmit} noValidate>
      {/* Verified Email Banner */}
      <div
        style={{
          display: 'flex',
          alignItems: 'center',
          gap: '8px',
          padding: '8px 12px',
          backgroundColor: '#f0fdf4',
          border: '1px solid #86efac',
          borderRadius: 'var(--border-radius)',
          color: '#166534',
          fontSize: 'var(--font-size-sm)',
          marginBottom: '18px'
        }}
      >
        <span aria-hidden="true" style={{ fontWeight: 'bold' }}>✓</span>
        <span>
          ایمیل احراز هویت شده: <strong>{email}</strong>
        </span>
      </div>

      <WireframeInput
        label="رمز عبور جدید"
        name="newPassword"
        type="password"
        value={newPassword}
        onChange={(e) => {
          setNewPassword(e.target.value);
          if (errors.newPassword) setErrors({ ...errors, newPassword: '' });
        }}
        placeholder="حداقل ۸ کاراکتر"
        hint="رمز عبور جدید باید حداقل ۸ کاراکتر و شامل حروف و ارقام باشد."
        error={errors.newPassword}
        required
        disabled={isLoading}
      />

      <WireframeInput
        label="تکرار رمز عبور جدید"
        name="confirmPassword"
        type="password"
        value={confirmPassword}
        onChange={(e) => {
          setConfirmPassword(e.target.value);
          if (errors.confirmPassword) setErrors({ ...errors, confirmPassword: '' });
        }}
        placeholder="تکرار رمز عبور جدید را وارد کنید"
        hint="باید دقیقاً با رمز عبور بالا یکسان باشد."
        error={errors.confirmPassword}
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
            marginTop: '8px',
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
        style={{ marginTop: '16px' }}
      >
        {isLoading ? 'در حال ثبت رمز جدید و ورود...' : 'ذخیره رمز عبور جدید و ورود خودکار'}
      </WireframeButton>
    </form>
  );
}
