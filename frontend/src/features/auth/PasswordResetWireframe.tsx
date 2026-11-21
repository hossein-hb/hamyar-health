import React, { useState } from 'react';
import { WireframeCard } from '../../components/common';
import StepIndicator, { StepItem } from './components/StepIndicator';
import EmailInputStep from './components/EmailInputStep';
import OtpVerificationStep from './components/OtpVerificationStep';
import NewPasswordStep from './components/NewPasswordStep';
import { authService } from '../../services/authService';
import { PasswordResetRequest } from '../../types/auth';

interface PasswordResetWireframeProps {
  onNavigate: (screenId: string) => void;
  onRoleChange?: (role: string) => void;
}

const PASSWORD_RESET_STEPS: StepItem[] = [
  { number: 1, title: 'ثبت ایمیل', description: 'دریافت کد بازیابی' },
  { number: 2, title: 'تأیید کد', description: 'ورود کد ارسال‌شده' },
  { number: 3, title: 'رمز جدید', description: 'تعیین رمز عبور تازه' }
];

export default function PasswordResetWireframe({ onNavigate, onRoleChange }: PasswordResetWireframeProps) {
  const [currentStep, setCurrentStep] = useState<number>(1);
  const [email, setEmail] = useState<string>('');
  const [otpCode, setOtpCode] = useState<string>('');
  const [verificationToken, setVerificationToken] = useState<string | undefined>(undefined);

  // Status & error states
  const [isLoading, setIsLoading] = useState<boolean>(false);
  const [stepError, setStepError] = useState<string>('');
  const [resendSuccessNotice, setResendSuccessNotice] = useState<string>('');
  const [demoCode, setDemoCode] = useState<string | null>(null);

  /**
   * Step 1: Send Recovery OTP to Email
   */
  const handleRequestOtp = async (inputEmail: string) => {
    setIsLoading(true);
    setStepError('');
    try {
      setEmail(inputEmail);
      const response = await authService.sendOtp(inputEmail, 'PASSWORD_RESET');
      const generatedCode = authService.getLastGeneratedOtp(inputEmail, 'PASSWORD_RESET');
      setDemoCode(generatedCode);

      setCurrentStep(2);
      setResendSuccessNotice(response.message || 'کد بازیابی به ایمیل شما ارسال شد.');
    } catch (err: any) {
      setStepError(err?.message || 'خطا در ارسال کد بازیابی. لطفاً مجدداً تلاش فرمایید.');
    } finally {
      setIsLoading(false);
    }
  };

  /**
   * Step 2: Verify OTP
   */
  const handleVerifyOtp = async (code: string) => {
    setIsLoading(true);
    setStepError('');
    try {
      const response = await authService.verifyOtp(email, code, 'PASSWORD_RESET');
      setOtpCode(code);
      setVerificationToken(response.verificationToken);
      setCurrentStep(3);
    } catch (err: any) {
      setStepError(err?.message || 'کد تأیید نامعتبر یا منقضی شده است.');
    } finally {
      setIsLoading(false);
    }
  };

  /**
   * Resend OTP in Step 2
   */
  const handleResendOtp = async () => {
    setStepError('');
    try {
      const response = await authService.sendOtp(email, 'PASSWORD_RESET');
      const generatedCode = authService.getLastGeneratedOtp(email, 'PASSWORD_RESET');
      setDemoCode(generatedCode);
      setResendSuccessNotice(response.message || 'کد بازیابی مجدداً ارسال گردید.');
    } catch (err: any) {
      setStepError(err?.message || 'خطا در ارسال مجدد کد بازیابی.');
      throw err;
    }
  };

  /**
   * Back to Step 1 (Edit Email)
   */
  const handleBackToEmail = () => {
    setStepError('');
    setResendSuccessNotice('');
    setCurrentStep(1);
  };

  /**
   * Step 3: Set New Password & Auto-login
   */
  const handleResetPassword = async (data: PasswordResetRequest) => {
    setIsLoading(true);
    setStepError('');
    try {
      const response = await authService.resetPassword(data);

      const userRole = response.user?.role === 'DOCTOR' ? 'doctor' : 'patient';
      if (onRoleChange) {
        onRoleChange(userRole);
      }

      // Automatically authenticate into dashboard
      if (userRole === 'doctor') {
        onNavigate('doctor-dashboard');
      } else {
        onNavigate('patient-dashboard');
      }
    } catch (err: any) {
      setStepError(err?.message || 'خطا در ثبت رمز عبور جدید.');
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div
      style={{
        maxWidth: '520px',
        margin: '40px auto',
        padding: '0 16px',
        width: '100%'
      }}
      aria-label="صفحه بازیابی رمز عبور ۳ مرحله‌ای با ایمیل"
    >
      <div style={{ textAlign: 'center', marginBottom: '24px' }}>
        <div
          className="wf-brand-logo"
          style={{ width: '64px', height: '64px', margin: '0 auto 12px', fontSize: '1.75rem' }}
        >
          [+]
        </div>
        <h1 style={{ fontSize: 'var(--font-size-2xl)', fontWeight: '800' }}>
          بازیابی رمز عبور
        </h1>
        <p style={{ fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
          تنظیم رمز عبور تازه با تأیید کد یک‌بار مصرف ایمیل
        </p>
      </div>

      <WireframeCard title="بازیابی و تغییر رمز عبور" tag={`مرحله ${currentStep} از ۳`}>
        {/* Step Indicator */}
        <StepIndicator steps={PASSWORD_RESET_STEPS} currentStep={currentStep} />

        {/* Step 1: Email Input */}
        {currentStep === 1 && (
          <EmailInputStep
            initialEmail={email}
            allowRoleSelection={false}
            onSubmit={handleRequestOtp}
            onNavigateLogin={() => onNavigate('login')}
            isLoading={isLoading}
            errorMessage={stepError}
            subtitle="کد بازیابی حساب به آدرس ایمیل ثبت‌نامی شما ارسال خواهد شد."
            submitButtonText="ارسال کد بازیابی به ایمیل"
          />
        )}

        {/* Step 2: OTP Verification */}
        {currentStep === 2 && (
          <OtpVerificationStep
            email={email}
            onVerify={handleVerifyOtp}
            onResendOtp={handleResendOtp}
            onBackToEmail={handleBackToEmail}
            isLoading={isLoading}
            errorMessage={stepError}
            resendSuccessMessage={resendSuccessNotice}
            initialCountdownSeconds={120}
            demoCode={demoCode}
          />
        )}

        {/* Step 3: Set New Password */}
        {currentStep === 3 && (
          <NewPasswordStep
            email={email}
            otpCode={otpCode}
            verificationToken={verificationToken}
            onSubmit={handleResetPassword}
            isLoading={isLoading}
            errorMessage={stepError}
          />
        )}
      </WireframeCard>
    </div>
  );
}
