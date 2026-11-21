import React, { useState } from 'react';
import { WireframeCard } from '../../components/common';
import StepIndicator, { StepItem } from './components/StepIndicator';
import EmailInputStep from './components/EmailInputStep';
import OtpVerificationStep from './components/OtpVerificationStep';
import RegistrationProfileStep from './components/RegistrationProfileStep';
import { authService } from '../../services/authService';
import { UserRole, RegisterRequest } from '../../types/auth';

interface RegisterWireframeProps {
  onNavigate: (screenId: string) => void;
  onRoleChange?: (role: string) => void;
}

const REGISTRATION_STEPS: StepItem[] = [
  { number: 1, title: 'ثبت ایمیل', description: 'دریافت کد یک‌بار مصرف' },
  { number: 2, title: 'تأیید ایمیل', description: 'ورود کد ارسال‌شده' },
  { number: 3, title: 'تکمیل حساب', description: 'رمز عبور و مشخصات' }
];

export default function RegisterWireframe({ onNavigate, onRoleChange }: RegisterWireframeProps) {
  const [currentStep, setCurrentStep] = useState<number>(1);
  const [email, setEmail] = useState<string>('');
  const [role, setRole] = useState<UserRole>('PATIENT');
  const [otpCode, setOtpCode] = useState<string>('');
  const [verificationToken, setVerificationToken] = useState<string | undefined>(undefined);

  // Status & error states
  const [isLoading, setIsLoading] = useState<boolean>(false);
  const [stepError, setStepError] = useState<string>('');
  const [resendSuccessNotice, setResendSuccessNotice] = useState<string>('');
  const [demoCode, setDemoCode] = useState<string | null>(null);

  /**
   * Step 1: Send OTP to Email
   */
  const handleRequestOtp = async (inputEmail: string, selectedRole?: UserRole) => {
    setIsLoading(true);
    setStepError('');
    try {
      if (selectedRole) {
        setRole(selectedRole);
      }
      setEmail(inputEmail);

      const response = await authService.sendOtp(inputEmail, 'REGISTRATION');
      const generatedCode = authService.getLastGeneratedOtp(inputEmail, 'REGISTRATION');
      setDemoCode(generatedCode);

      setCurrentStep(2);
      setResendSuccessNotice(response.message || 'کد تأیید به ایمیل شما ارسال شد.');
    } catch (err: any) {
      setStepError(err?.message || 'خطا در ارسال کد تأیید. لطفاً مجدداً تلاش کنید.');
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
      const response = await authService.verifyOtp(email, code, 'REGISTRATION');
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
      const response = await authService.sendOtp(email, 'REGISTRATION');
      const generatedCode = authService.getLastGeneratedOtp(email, 'REGISTRATION');
      setDemoCode(generatedCode);
      setResendSuccessNotice(response.message || 'کد جدید ارسال شد.');
    } catch (err: any) {
      setStepError(err?.message || 'خطا در ارسال مجدد کد تأیید.');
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
   * Step 3: Complete Profile & Credentials
   */
  const handleCompleteRegistration = async (data: RegisterRequest) => {
    setIsLoading(true);
    setStepError('');
    try {
      const authResponse = await authService.register(data);

      const appRole = authResponse.user.role === 'DOCTOR' ? 'doctor' : 'patient';
      if (onRoleChange) {
        onRoleChange(appRole);
      }

      // Automatically log the user into the site/dashboard
      if (appRole === 'doctor') {
        onNavigate('doctor-dashboard');
      } else {
        onNavigate('patient-dashboard');
      }
    } catch (err: any) {
      setStepError(err?.message || 'خطا در تکمیل ثبت‌نام. لطفاً اطلاعات ورودی را بررسی نمایید.');
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div
      style={{
        maxWidth: '540px',
        margin: '40px auto',
        padding: '0 16px',
        width: '100%'
      }}
      aria-label="صفحه ثبت‌نام ۳ مرحله‌ای در سامانه"
    >
      <div style={{ textAlign: 'center', marginBottom: '24px' }}>
        <div
          className="wf-brand-logo"
          style={{ width: '64px', height: '64px', margin: '0 auto 12px', fontSize: '1.75rem' }}
        >
          [+]
        </div>
        <h1 style={{ fontSize: 'var(--font-size-2xl)', fontWeight: '800' }}>
          ثبت‌نام در همیار سلامت
        </h1>
        <p style={{ fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
          ایجاد حساب با تأیید ایمیل و ورود مستقیم به سامانه
        </p>
      </div>

      <WireframeCard title="فرایند ثبت‌نام کاربر" tag={`مرحله ${currentStep} از ۳`}>
        {/* Step Indicator */}
        <StepIndicator steps={REGISTRATION_STEPS} currentStep={currentStep} />

        {/* Step 1: Email Input */}
        {currentStep === 1 && (
          <EmailInputStep
            initialEmail={email}
            initialRole={role}
            allowRoleSelection={true}
            onSubmit={handleRequestOtp}
            onNavigateLogin={() => onNavigate('login')}
            isLoading={isLoading}
            errorMessage={stepError}
            subtitle="کد فعال‌سازی و تأیید یک‌بار مصرف به این ایمیل ارسال می‌شود."
            submitButtonText="ارسال کد تأیید به ایمیل و ادامه"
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

        {/* Step 3: Complete Profile & Credentials */}
        {currentStep === 3 && (
          <RegistrationProfileStep
            email={email}
            role={role}
            verificationToken={verificationToken}
            otpCode={otpCode}
            onSubmit={handleCompleteRegistration}
            isLoading={isLoading}
            errorMessage={stepError}
          />
        )}
      </WireframeCard>
    </div>
  );
}
