import React, { useState } from 'react';
import {
  WireframeCard,
  WireframeButton,
  WireframeInput
} from '../../components/common';

/**
 * B1-09: E. Registration Page Wireframe
 * Features:
 * - Full name
 * - Mobile number
 * - Password or verification placeholder
 * - Account type selector
 * - Registration action
 * - Link to login
 */
export default function RegisterWireframe({ onNavigate, onRoleChange }) {
  const [role, setRole] = useState('patient');
  const [fullName, setFullName] = useState('');
  const [mobile, setMobile] = useState('');
  const [password, setPassword] = useState('');
  const [emergencyPhone, setEmergencyPhone] = useState('');

  const handleRegister = (e) => {
    e.preventDefault();
    if (onRoleChange) onRoleChange(role);
    alert('حساب کاربری شما با موفقیت ایجاد شد (شبیه‌سازی). اکنون وارد می‌شوید.');
    if (role === 'doctor') {
      onNavigate('doctor-dashboard');
    } else {
      onNavigate('patient-dashboard');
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
      aria-label="صفحه ثبت‌نام در سامانه"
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
          ایجاد حساب جدید برای دسترسی به امکانات یادآوری و نوبت‌دهی
        </p>
      </div>

      <WireframeCard title="اطلاعات حساب کاربری" tag="ثبت‌نام جدید">
        <form onSubmit={handleRegister}>
          {/* Role Selection */}
          <div style={{ marginBottom: '16px' }}>
            <label className="wf-label" style={{ marginBottom: '6px' }}>
              نوع حساب کاربری:
            </label>
            <div className="wf-grid-2">
              <button
                type="button"
                onClick={() => setRole('patient')}
                style={{
                  border: role === 'patient' ? '2px solid #18181b' : '1px solid var(--color-border)',
                  backgroundColor: role === 'patient' ? '#e4e4e7' : '#ffffff',
                  padding: '12px',
                  fontWeight: role === 'patient' ? 'bold' : 'normal',
                  borderRadius: 'var(--border-radius)',
                  cursor: 'pointer'
                }}
              >
                بیمار / کاربر سلامت
              </button>
              <button
                type="button"
                onClick={() => setRole('doctor')}
                style={{
                  border: role === 'doctor' ? '2px solid #18181b' : '1px solid var(--color-border)',
                  backgroundColor: role === 'doctor' ? '#e4e4e7' : '#ffffff',
                  padding: '12px',
                  fontWeight: role === 'doctor' ? 'bold' : 'normal',
                  borderRadius: 'var(--border-radius)',
                  cursor: 'pointer'
                }}
              >
                پزشک متخصص
              </button>
            </div>
          </div>

          <WireframeInput
            label="نام و نام خانوادگی کامل"
            name="fullName"
            value={fullName}
            onChange={(e) => setFullName(e.target.value)}
            placeholder="مثال: احمد رضایی"
            hint="نام رسمی جهت ثبت در پرونده پزشکی"
            required
          />

          <WireframeInput
            label="شماره تلفن همراه"
            name="mobile"
            type="tel"
            value={mobile}
            onChange={(e) => setMobile(e.target.value)}
            placeholder="۰۹۱۲۳۴۵۶۷۸۹"
            hint="کد فعال‌سازی به این شماره ارسال خواهد شد"
            required
          />

          <WireframeInput
            label="تعیین رمز عبور (یا روش ورود با کد پیامکی)"
            name="password"
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="رمز عبور دلخواه (حداقل ۸ نویسه)"
            hint="می‌توانید بعداً با پیامک یک‌بار مصرف نیز وارد شوید"
            required
          />

          {role === 'patient' && (
            <WireframeInput
              label="شماره تماس همراه یا فرزند (اختیاری)"
              name="emergencyPhone"
              type="tel"
              value={emergencyPhone}
              onChange={(e) => setEmergencyPhone(e.target.value)}
              placeholder="۰۹۱۲۹۸۷۶۵۴۳"
              hint="جهت اطلاع‌رسانی در صورت عدم مصرف داروهای حساس"
            />
          )}

          {role === 'doctor' && (
            <WireframeInput
              label="شماره نظام پزشکی"
              name="medicalLicense"
              placeholder="مثال: ۱۲۳۴۵۶"
              hint="جهت تأیید هویت پزشک توسط مدیر سامانه"
              required
            />
          )}

          <WireframeButton
            type="submit"
            variant="primary"
            size="lg"
            fullWidth
            style={{ marginTop: '12px' }}
          >
            تکمیل ثبت‌نام و ورود
          </WireframeButton>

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
              onClick={() => onNavigate('login')}
              style={{ fontWeight: 'bold' }}
            >
              ورود به حساب کاربری
            </a>
          </div>
        </form>
      </WireframeCard>
    </div>
  );
}
