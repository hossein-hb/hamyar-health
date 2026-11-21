import React, { useState } from 'react';
import { WireframeButton, WireframeInput } from '../../../components/common';
import { UserRole, RegisterRequest } from '../../../types/auth';

interface RegistrationProfileStepProps {
  email: string;
  role: UserRole;
  verificationToken?: string;
  otpCode: string;
  onSubmit: (data: RegisterRequest) => Promise<void>;
  isLoading: boolean;
  errorMessage?: string;
}

export default function RegistrationProfileStep({
  email,
  role,
  verificationToken,
  otpCode,
  onSubmit,
  isLoading,
  errorMessage
}: RegistrationProfileStepProps) {
  const [fullName, setFullName] = useState<string>('');
  const [nationalId, setNationalId] = useState<string>('');
  const [password, setPassword] = useState<string>('');
  const [confirmPassword, setConfirmPassword] = useState<string>('');
  const [phone, setPhone] = useState<string>('');
  const [birthDate, setBirthDate] = useState<string>('');
  const [medicalLicense, setMedicalLicense] = useState<string>('');
  const [specialtyId, setSpecialtyId] = useState<number>(1);

  // Field validation errors
  const [errors, setErrors] = useState<Record<string, string>>({});

  const validate = (): boolean => {
    const newErrors: Record<string, string> = {};

    if (!fullName.trim()) {
      newErrors.fullName = 'وارد کردن نام و نام خانوادگی الزامی است.';
    }

    const cleanNationalId = nationalId.trim();
    if (!cleanNationalId) {
      newErrors.nationalId = 'کد ملی الزامی است.';
    } else if (!/^\d{10}$/.test(cleanNationalId)) {
      newErrors.nationalId = 'کد ملی باید دقیقاً ۱۰ رقم باشد.';
    }

    if (!password) {
      newErrors.password = 'وارد کردن رمز عبور الزامی است.';
    } else if (password.length < 8) {
      newErrors.password = 'رمز عبور باید حداقل ۸ کاراکتر باشد.';
    } else if (!/[a-zA-Z]/.test(password) || !/\d/.test(password)) {
      newErrors.password = 'رمز عبور باید شامل حداقل یک حرف انگلیسی و یک عدد باشد.';
    }

    if (!confirmPassword) {
      newErrors.confirmPassword = 'تکرار رمز عبور الزامی است.';
    } else if (password !== confirmPassword) {
      newErrors.confirmPassword = 'رمز عبور و تکرار آن یکسان نیستند.';
    }

    if (phone.trim() && !/^0\d{10}$/.test(phone.trim())) {
      newErrors.phone = 'شماره تلفن باید ۱۱ رقم با پیش‌شماره ۰۹ باشد.';
    }

    if (role === 'DOCTOR' && !medicalLicense.trim()) {
      newErrors.medicalLicense = 'شماره نظام پزشکی الزامی است.';
    }

    setErrors(newErrors);
    return Object.keys(newErrors).length === 0;
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!validate()) return;

    await onSubmit({
      email,
      role,
      fullName: fullName.trim(),
      nationalId: nationalId.trim(),
      password,
      phone: phone.trim() || undefined,
      birthDate: birthDate.trim() || undefined,
      medicalLicense: role === 'DOCTOR' ? medicalLicense.trim() : undefined,
      specialtyId: role === 'DOCTOR' ? specialtyId : undefined,
      signupToken: verificationToken || otpCode || 'mock_signup_token',
      verificationToken,
      otpCode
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
          ایمیل تأیید شده: <strong>{email}</strong> ({role === 'DOCTOR' ? 'پزشک' : 'کاربر سلامت'})
        </span>
      </div>

      <WireframeInput
        label="نام و نام خانوادگی کامل"
        name="fullName"
        value={fullName}
        onChange={(e) => {
          setFullName(e.target.value);
          if (errors.fullName) setErrors({ ...errors, fullName: '' });
        }}
        placeholder="مثال: احمد رضایی"
        hint="نام رسمی و واقعی جهت درج در پرونده و نسخه‌ها"
        error={errors.fullName}
        required
        disabled={isLoading}
      />

      <WireframeInput
        label="کد ملی (۱۰ رقمی)"
        name="nationalId"
        type="text"
        value={nationalId}
        onChange={(e) => {
          setNationalId(e.target.value);
          if (errors.nationalId) setErrors({ ...errors, nationalId: '' });
        }}
        placeholder="0012345678"
        hint="کد ملی ده رقمی معتبر بدون خط تیره"
        error={errors.nationalId}
        required
        disabled={isLoading}
      />

      <div className="wf-grid-2" style={{ gap: '12px' }}>
        <WireframeInput
          label="رمز عبور"
          name="password"
          type="password"
          value={password}
          onChange={(e) => {
            setPassword(e.target.value);
            if (errors.password) setErrors({ ...errors, password: '' });
          }}
          placeholder="حداقل ۸ کاراکتر"
          hint="شامل حداقل یک حرف و یک عدد"
          error={errors.password}
          required
          disabled={isLoading}
        />

        <WireframeInput
          label="تکرار رمز عبور"
          name="confirmPassword"
          type="password"
          value={confirmPassword}
          onChange={(e) => {
            setConfirmPassword(e.target.value);
            if (errors.confirmPassword) setErrors({ ...errors, confirmPassword: '' });
          }}
          placeholder="تکرار همان رمز عبور"
          error={errors.confirmPassword}
          required
          disabled={isLoading}
        />
      </div>

      <div className="wf-grid-2" style={{ gap: '12px' }}>
        <WireframeInput
          label="شماره تلفن همراه (اختیاری)"
          name="phone"
          type="tel"
          value={phone}
          onChange={(e) => {
            setPhone(e.target.value);
            if (errors.phone) setErrors({ ...errors, phone: '' });
          }}
          placeholder="09121234567"
          hint="جهت ارتباط در پرونده بیمار"
          error={errors.phone}
          disabled={isLoading}
        />

        <WireframeInput
          label="تاریخ تولد (اختیاری)"
          name="birthDate"
          type="text"
          value={birthDate}
          onChange={(e) => setBirthDate(e.target.value)}
          placeholder="1350/01/01 یا YYYY-MM-DD"
          hint="جهت تطبیق سن و تجویز داروها"
          disabled={isLoading}
        />
      </div>

      {role === 'DOCTOR' && (
        <div style={{ marginTop: '12px', padding: '12px', backgroundColor: '#fafafa', borderRadius: 'var(--border-radius)', border: '1px solid var(--color-border-light)' }}>
          <div style={{ fontWeight: '700', marginBottom: '8px', fontSize: 'var(--font-size-sm)' }}>
            اطلاعات حرفه‌ای پزشک
          </div>
          <WireframeInput
            label="شماره نظام پزشکی"
            name="medicalLicense"
            value={medicalLicense}
            onChange={(e) => {
              setMedicalLicense(e.target.value);
              if (errors.medicalLicense) setErrors({ ...errors, medicalLicense: '' });
            }}
            placeholder="مثال: 123456"
            hint="شماره معتبر نظام پزشکی جهت احراز صلاحیت"
            error={errors.medicalLicense}
            required
            disabled={isLoading}
          />

          <div style={{ marginBottom: '16px' }}>
            <label className="wf-label" htmlFor="doctor-specialty-select">
              تخصص پزشکی:
            </label>
            <select
              id="doctor-specialty-select"
              className="wf-input"
              value={specialtyId}
              onChange={(e) => setSpecialtyId(Number(e.target.value))}
              disabled={isLoading}
              style={{ width: '100%', padding: '10px' }}
            >
              <option value={1}>پزشکی عمومی</option>
              <option value={2}>قلب و عروق</option>
              <option value={3}>داخلی و غدد</option>
              <option value={4}>اعصاب و روان</option>
              <option value={5}>چشم‌پزشکی</option>
            </select>
          </div>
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
            marginTop: '12px',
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
        {isLoading ? 'در حال ثبت‌نام و ورود خودکار...' : 'تکمیل ثبت‌نام و ورود به سامانه'}
      </WireframeButton>
    </form>
  );
}
