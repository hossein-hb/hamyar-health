import React from 'react';

/**
 * Low-Fidelity Wireframe Sidebar Component (Desktop)
 * Structural navigation list with high readability and clear focus indicators
 */
export default function WireframeSidebar({
  activeScreen,
  onNavigate,
  role = 'patient'
}) {
  const patientNavItems = [
    { id: 'patient-dashboard', label: 'داشبورد بیمار (خانه)', icon: '[⌂]' },
    { id: 'reminders-list', label: 'لیست تمام یادآورها', icon: '[⏰]' },
    { id: 'reminder-create', label: 'ایجاد یادآور جدید', icon: '[+]' },
    { id: 'my-schedule', label: 'برنامه من', icon: '[📅]' },
    { id: 'doctors-list', label: 'نوبت‌دهی و پزشکان', icon: '[🩺]' },
    { id: 'initial-assessment', label: 'ارزیابی اولیه علائم', icon: '[📋]' },
    { id: 'settings', label: 'تنظیمات حساب', icon: '[⚙]' }
  ];

  const doctorNavItems = [
    { id: 'doctor-dashboard', label: 'داشبورد پزشک', icon: '[⌂]' },
    { id: 'doctor-availability', label: 'مدیریت زمان‌های حضور', icon: '[⏱]' },
    { id: 'doctor-appointments', label: 'لیست ویزیت‌های پیش‌رو', icon: '[👥]' },
    { id: 'settings', label: 'تنظیمات پروفایل', icon: '[⚙]' }
  ];

  const commonNavItems = [
    { id: 'accessibility-guidelines', label: 'راهنمای دسترسی‌پذیری', icon: '[♿]' },
    { id: 'login', label: 'صفحه ورود / عضویت', icon: '[🔒]' }
  ];

  const currentNav = role === 'doctor' ? doctorNavItems : patientNavItems;

  return (
    <aside className="wf-sidebar" aria-label="منوی اصلی سامانه">
      <div style={{ marginBottom: '12px', fontWeight: '700', fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
        {role === 'doctor' ? 'منوی پزشک' : 'منوی بیمار'}
      </div>

      <nav className="wf-sidebar-nav">
        {currentNav.map((item) => {
          const isActive = activeScreen === item.id;
          return (
            <button
              key={item.id}
              type="button"
              className={`wf-nav-item ${isActive ? 'active' : ''}`}
              onClick={() => onNavigate(item.id)}
              aria-current={isActive ? 'page' : undefined}
            >
              <span>{item.label}</span>
              <span aria-hidden="true">{item.icon}</span>
            </button>
          );
        })}
      </nav>

      <div style={{ marginTop: 'auto', paddingTop: '16px', borderTop: '1px solid var(--color-border-light)' }}>
        <div style={{ marginBottom: '8px', fontWeight: '700', fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
          راهنما و دسترسی
        </div>
        <nav className="wf-sidebar-nav">
          {commonNavItems.map((item) => {
            const isActive = activeScreen === item.id;
            return (
              <button
                key={item.id}
                type="button"
                className={`wf-nav-item ${isActive ? 'active' : ''}`}
                onClick={() => onNavigate(item.id)}
                aria-current={isActive ? 'page' : undefined}
              >
                <span>{item.label}</span>
                <span aria-hidden="true">{item.icon}</span>
              </button>
            );
          })}
        </nav>
      </div>
    </aside>
  );
}
