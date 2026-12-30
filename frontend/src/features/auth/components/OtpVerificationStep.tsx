import React, { useState, useEffect } from 'react';
import { WireframeButton, WireframeInput } from '../../../components/common';

interface OtpVerificationStepProps {
  email: string;
  onVerify: (code: string) => Promise<void>;
  onResendOtp: () => Promise<void>;
  onBackToEmail: () => void;
  isLoading: boolean;
  errorMessage?: string;
  resendSuccessMessage?: string;
  initialCountdownSeconds?: number;
  demoCode?: string | null;
}

export default function OtpVerificationStep({
  email,
  onVerify,
  onResendOtp,
  onBackToEmail,
  isLoading,
  errorMessage,
  resendSuccessMessage,
  initialCountdownSeconds = 120,
  demoCode
}: OtpVerificationStepProps) {
  const [code, setCode] = useState<string>('');
  const [codeError, setCodeError] = useState<string>('');
  const [countdown, setCountdown] = useState<number>(initialCountdownSeconds);
  const [isResending, setIsResending] = useState<boolean>(false);
  const [feedbackNotice, setFeedbackNotice] = useState<string>('');

  useEffect(() => {
    let timer: ReturnType<typeof setInterval> | null = null;
    if (countdown > 0) {
      timer = setInterval(() => {
        setCountdown((prev) => (prev > 0 ? prev - 1 : 0));
      }, 1000);
    }
    return () => {
      if (timer) clearInterval(timer);
    };
  }, [countdown]);

  const formatTimer = (seconds: number): string => {
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    const formattedM = m < 10 ? `۰${m}` : `${m}`;
    const formattedS = s < 10 ? `۰${s}` : `${s}`;
    return `${formattedM}:${formattedS}`;
  };

  const handleResend = async () => {
    if (countdown > 0 || isResending) return;
    setIsResending(true);
    setFeedbackNotice('');
    try {
      await onResendOtp();
      setCountdown(initialCountdownSeconds);
      setFeedbackNotice('کد جدید به آدرس ایمیل شما ارسال شد.');
    } catch (err: any) {
      // Error handled by parent or displayed in errorMessage
    } finally {
      setIsResending(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleanCode = code.trim();
    if (!cleanCode) {
      setCodeError('لطفاً کد تأیید ارسال‌شده به ایمیل را وارد نمایید.');
      return;
    }
    if (cleanCode.length < 4) {
      setCodeError('کد تأیید باید حداقل ۴ یا ۶ رقم باشد.');
      return;
    }
    setCodeError('');
    await onVerify(cleanCode);
  };

  return (
    <form onSubmit={handleSubmit} noValidate>
      {/* Email Info & Change Email Button */}
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          backgroundColor: '#f4f4f5',
          border: '1px solid var(--color-border)',
          borderRadius: 'var(--border-radius)',
          padding: '10px 14px',
          marginBottom: '18px'
        }}
      >
        <div>
          <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
            کد تأیید به ایمیل زیر ارسال شد:
          </div>
          <div style={{ fontWeight: '700', fontSize: 'var(--font-size-sm)', direction: 'ltr', textAlign: 'center' }}>
            {email}
          </div>
        </div>
        <button
          type="button"
          onClick={onBackToEmail}
          style={{
            background: 'none',
            border: 'none',
            color: '#18181b',
            textDecoration: 'underline',
            cursor: 'pointer',
            fontSize: 'var(--font-size-xs)',
            fontWeight: '600'
          }}
          aria-label="ویرایش یا تغییر آدرس ایمیل"
        >
          ویرایش ایمیل
        </button>
      </div>

      {/* Demo helper hint if available */}
      {demoCode && (
        <div
          style={{
            padding: '8px 12px',
            backgroundColor: '#eff6ff',
            border: '1px dashed #3b82f6',
            borderRadius: 'var(--border-radius)',
            color: '#1e40af',
            fontSize: 'var(--font-size-xs)',
            marginBottom: '16px',
            textAlign: 'center'
          }}
        >
          کد تستی شبیه‌سازی‌شده (جهت ارزیابی و تست): <strong>{demoCode}</strong>
        </div>
      )}

      {/* OTP Input */}
      <WireframeInput
        label="کد تأیید ایمیل"
        name="otpCode"
        type="text"
        value={code}
        onChange={(e) => {
          setCode(e.target.value);
          if (codeError) setCodeError('');
        }}
        placeholder="کد ۶ رقمی را وارد کنید"
        hint="کد ارسال‌شده به صندوق ورودی یا هرزنامه (Spam) ایمیل خود را وارد نمایید."
        error={codeError}
        required
        disabled={isLoading}
      />

      {/* Countdown Timer & Resend Button */}
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          marginBottom: '16px',
          fontSize: 'var(--font-size-sm)'
        }}
      >
        <span style={{ color: 'var(--color-text-muted)' }}>
          {countdown > 0 ? (
            <>
              زمان باقی‌مانده تا ارسال مجدد: <strong>{formatTimer(countdown)}</strong>
            </>
          ) : (
            <span style={{ color: '#dc2626' }}>مهلت اعتبار کد به پایان رسید.</span>
          )}
        </span>

        <button
          type="button"
          onClick={handleResend}
          disabled={countdown > 0 || isResending || isLoading}
          style={{
            background: 'none',
            border: 'none',
            color: countdown > 0 ? 'var(--color-text-muted)' : '#2563eb',
            textDecoration: countdown > 0 ? 'none' : 'underline',
            cursor: countdown > 0 ? 'not-allowed' : 'pointer',
            fontWeight: '600',
            fontSize: 'var(--font-size-sm)'
          }}
        >
          {isResending ? 'در حال ارسال مجدد...' : 'ارسال مجدد کد'}
        </button>
      </div>

      {/* Feedback notice on resend */}
      {(feedbackNotice || resendSuccessMessage) && (
        <div
          style={{
            padding: '8px 12px',
            backgroundColor: '#f0fdf4',
            border: '1px solid #22c55e',
            borderRadius: 'var(--border-radius)',
            color: '#15803d',
            fontSize: 'var(--font-size-xs)',
            marginBottom: '14px'
          }}
        >
          {feedbackNotice || resendSuccessMessage}
        </div>
      )}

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
        {isLoading ? 'در حال بررسی کد...' : 'تأیید و ادامه'}
      </WireframeButton>
    </form>
  );
}
