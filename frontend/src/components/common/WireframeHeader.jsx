import React from 'react';
import WireframeButton from './WireframeButton';

/**
 * Low-Fidelity Wireframe Header Component
 * Contains branding, screen title, and user profile box
 */
export default function WireframeHeader({
  activeRole = 'patient', // 'patient' | 'doctor'
  userName = 'کاربر گرامی',
  onNavigate,
  currentScreen
}) {
  const isDoctor = activeRole === 'doctor';

  return (
    <header className="wf-header">
      <div
        className="wf-header-brand"
        onClick={() => onNavigate && onNavigate(isDoctor ? 'doctor-dashboard' : 'patient-dashboard')}
        role="button"
        tabIndex={0}
        aria-label="بازگشت به صفحه اصلی همیار"
        onKeyDown={(e) => {
          if (e.key === 'Enter' || e.key === ' ') {
            e.preventDefault();
            onNavigate && onNavigate(isDoctor ? 'doctor-dashboard' : 'patient-dashboard');
          }
        }}
        style={{ cursor: 'pointer' }}
      >
        <div className="wf-brand-logo" aria-hidden="true">
          [+]
        </div>
        <div className="wf-brand-text">
          <h1>همیار</h1>
          <p>دستیار هوشمند سلامت و مدیریت یادآورها</p>
        </div>
      </div>

      <div className="wf-header-user">
        <div style={{ textAlign: 'left', lineHeight: 1.3 }}>
          <div style={{ fontWeight: 'bold', fontSize: 'var(--font-size-base)' }}>{userName}</div>
          <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
            {isDoctor ? 'نقش: پزشک متخصص' : 'نقش: بیمار / کاربر سامانه'}
          </div>
        </div>

        <div className="wf-avatar-box" title="تصویر پروفایل کاربر">
          {isDoctor ? 'دکتر' : 'کاربر'}
        </div>

        <div style={{ display: 'flex', gap: '6px' }}>
          <WireframeButton
            variant="outline"
            onClick={() => onNavigate('settings')}
            ariaLabel="تنظیمات سامانه"
          >
            تنظیمات
          </WireframeButton>
          <WireframeButton
            variant="secondary"
            onClick={() => onNavigate('login')}
            ariaLabel="خروج از حساب یا ورود مجدد"
          >
            خروج
          </WireframeButton>
        </div>
      </div>
    </header>
  );
}
