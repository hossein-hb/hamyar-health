import React, { useState } from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeSection
} from '../../components/common';

/**
 * B1-08: Patient Homepage / Dashboard Wireframe
 * Features:
 * - Header area with greeting and profile summary
 * - Quick action buttons: «یادآور جدید», «برنامه من», «نوبت‌دهی پزشک», «ارزیابی اولیه», «تنظیمات»
 * - Today's reminders section titled «یادآورهای امروز» with realistic items
 * - Toggleable empty state display for wireframe evaluation
 * - Upcoming appointment preview card
 */
export default function PatientDashboardWireframe({ onNavigate }) {
  const [showEmptyState, setShowEmptyState] = useState(false);

  const sampleReminders = [
    {
      id: 1,
      time: '۰۸:۳۰ صبح',
      title: 'قرص متفورمین ۵۰۰ میلی‌گرم',
      category: 'دارو',
      instruction: 'همراه با صبحانه و یک لیوان آب کامل',
      status: 'مصرف شده',
      isCompleted: true
    },
    {
      id: 2,
      time: '۱۳:۱۵ ظهر',
      title: 'قرص لوزارتان ۲۵ (فشار خون)',
      category: 'دارو',
      instruction: 'بعد از صرف ناهار',
      status: 'در انتظار مصرف',
      isCompleted: false
    },
    {
      id: 3,
      time: '۱۷:۰۰ عصر',
      title: 'اندازه‌گیری و ثبت قند خون',
      category: 'پایش سلامت',
      instruction: 'ثبت در سامانه پیش از وعده عصرانه',
      status: 'در انتظار انجام',
      isCompleted: false
    },
    {
      id: 4,
      time: '۲۱:۰۰ شب',
      title: 'قطره چشمی اشک مصنوعی',
      category: 'دارو',
      instruction: 'دو قطره در چشم راست',
      status: 'زمان‌بندی شده',
      isCompleted: false
    }
  ];

  return (
    <div className="wf-patient-dashboard" aria-label="داشبورد بیمار">
      <WireframePageTitle
        title="صفحه اصلی بیمار (خانه)"
        subtitle="نمای کلی وضعیت سلامت، یادآورهای روزانه و دسترسی سریع به خدمات"
        action={
          <div style={{ display: 'flex', gap: '8px' }}>
            <WireframeButton
              variant="outline"
              onClick={() => setShowEmptyState(!showEmptyState)}
              ariaLabel="تغییر وضعیت به حالت خالی برای تست"
            >
              {showEmptyState ? 'نمایش لیست نمونه' : 'نمایش حالت خالی (Empty State)'}
            </WireframeButton>
          </div>
        }
      />

      {/* Greeting and Quick Info Card */}
      <WireframeCard className="highlight" style={{ marginBottom: 'var(--spacing-lg)' }}>
        <div className="wf-flex-between" style={{ flexWrap: 'wrap' }}>
          <div>
            <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
              امروز: دوشنبه، ۱۴ اسفند ۱۴۰۲
            </div>
            <h2 style={{ fontSize: 'var(--font-size-xl)', fontWeight: '800', marginTop: '4px' }}>
              سلام، احمد رضایی عزیز
            </h2>
            <p style={{ fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
              شما امروز ۴ برنامه سلامت دارید (۱ مورد انجام شده، ۳ مورد باقی‌مانده).
            </p>
          </div>
          <div style={{ display: 'flex', gap: '8px', marginTop: '10px' }}>
            <span className="wf-tag">حساب فعال</span>
            <span className="wf-tag">مخاطب اضطراری: متصل</span>
          </div>
        </div>
      </WireframeCard>

      {/* Prominent Actions Bar */}
      <WireframeSection title="اقدامات اصلی و دسترسی سریع">
        <div className="wf-grid-3">
          <WireframeCard style={{ textAlign: 'center', backgroundColor: '#ffffff' }}>
            <div style={{ fontSize: '2rem', marginBottom: '8px' }}>[⏰+]</div>
            <h3 style={{ fontSize: 'var(--font-size-lg)', marginBottom: '8px' }}>یادآور جدید</h3>
            <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginBottom: '16px' }}>
              افزودن یادآوری مصرف دارو، آزمایش یا فعالیت روزمره
            </p>
            <WireframeButton
              variant="primary"
              size="lg"
              fullWidth
              onClick={() => onNavigate('reminder-create')}
            >
              + ثبت یادآور جدید
            </WireframeButton>
          </WireframeCard>

          <WireframeCard style={{ textAlign: 'center', backgroundColor: '#ffffff' }}>
            <div style={{ fontSize: '2rem', marginBottom: '8px' }}>[📅]</div>
            <h3 style={{ fontSize: 'var(--font-size-lg)', marginBottom: '8px' }}>برنامه من</h3>
            <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginBottom: '16px' }}>
              مشاهده تقویم هفتگی و زمان‌بندی کامل اقدامات سلامت
            </p>
            <WireframeButton
              variant="secondary"
              size="lg"
              fullWidth
              onClick={() => onNavigate('my-schedule')}
            >
              مشاهده برنامه من
            </WireframeButton>
          </WireframeCard>

          <WireframeCard style={{ textAlign: 'center', backgroundColor: '#ffffff' }}>
            <div style={{ fontSize: '2rem', marginBottom: '8px' }}>[🩺]</div>
            <h3 style={{ fontSize: 'var(--font-size-lg)', marginBottom: '8px' }}>رزرو نوبت پزشک</h3>
            <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginBottom: '16px' }}>
              جستجوی پزشک متخصص و انتخاب زمان ویزیت حضوری یا مجازی
            </p>
            <WireframeButton
              variant="secondary"
              size="lg"
              fullWidth
              onClick={() => onNavigate('doctors-list')}
            >
              لیست پزشکان و نوبت‌دهی
            </WireframeButton>
          </WireframeCard>
        </div>
      </WireframeSection>

      {/* Section: Today's Reminders («یادآورهای امروز») */}
      <WireframeSection
        title="یادآورهای امروز"
        description="لیست داروها و کارهای مراقبتی زمان‌بندی شده برای تاریخ امروز"
        action={
          <WireframeButton
            variant="outline"
            onClick={() => onNavigate('reminder-create')}
          >
            + یادآور جدید
          </WireframeButton>
        }
      >
        {showEmptyState ? (
          /* Clear Empty State */
          <div className="wf-empty-state" role="status" aria-label="وضعیت بدون یادآور">
            <div className="wf-empty-icon" aria-hidden="true">[∅]</div>
            <h3 style={{ fontSize: 'var(--font-size-lg)', fontWeight: '700', marginBottom: '8px' }}>
              هیچ یادآوری برای امروز ثبت نشده است
            </h3>
            <p style={{ fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)', maxWidth: '480px', margin: '0 auto 20px' }}>
              شما در حال حاضر هیچ داروی زمان‌بندی شده یا نوبت پزشکی برای امروز ندارید. می‌توانید با دکمه زیر اولین یادآور خود را ایجاد کنید.
            </p>
            <WireframeButton
              variant="primary"
              size="lg"
              onClick={() => onNavigate('reminder-create')}
            >
              + ثبت اولین یادآور امروز
            </WireframeButton>
          </div>
        ) : (
          /* Populated List of Reminders */
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            {sampleReminders.map((reminder) => (
              <div
                key={reminder.id}
                style={{
                  border: '2px solid var(--color-border)',
                  backgroundColor: reminder.isCompleted ? '#f3f4f6' : '#ffffff',
                  padding: '16px',
                  borderRadius: 'var(--border-radius)',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  flexWrap: 'wrap',
                  gap: '12px'
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: '16px' }}>
                  {/* Time box */}
                  <div
                    style={{
                      border: '2px solid var(--color-border-dark)',
                      padding: '8px 14px',
                      textAlign: 'center',
                      minWidth: '95px',
                      backgroundColor: '#f9fafb'
                    }}
                  >
                    <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>ساعت</div>
                    <div style={{ fontWeight: '800', fontSize: 'var(--font-size-base)' }}>{reminder.time}</div>
                  </div>

                  {/* Reminder details */}
                  <div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                      <span style={{ fontWeight: '700', fontSize: 'var(--font-size-lg)' }}>
                        {reminder.title}
                      </span>
                      <span className="wf-tag">{reminder.category}</span>
                    </div>
                    <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                      {reminder.instruction}
                    </div>
                  </div>
                </div>

                {/* Status tag and actions */}
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                  <div
                    style={{
                      border: '1px solid var(--color-border)',
                      padding: '6px 12px',
                      fontSize: 'var(--font-size-sm)',
                      fontWeight: '700',
                      backgroundColor: reminder.isCompleted ? '#e4e4e7' : '#ffffff'
                    }}
                  >
                    وضعیت: {reminder.status}
                  </div>

                  {!reminder.isCompleted && (
                    <WireframeButton
                      variant="primary"
                      onClick={() => alert('ثبت مصرف یادآور (شبیه‌سازی)')}
                    >
                      ثبت مصرف
                    </WireframeButton>
                  )}

                  <WireframeButton
                    variant="outline"
                    onClick={() => onNavigate('reminder-edit')}
                  >
                    ویرایش
                  </WireframeButton>
                </div>
              </div>
            ))}
          </div>
        )}
      </WireframeSection>

      {/* Secondary Modules: Appointments & Initial Assessment */}
      <div className="wf-grid-2">
        <WireframeCard title="نوبت ویزیت بعدی شما" tag="ویزیت تأیید شده">
          <div style={{ display: 'flex', gap: '16px', alignItems: 'center', marginBottom: '16px' }}>
            <div className="wf-avatar-box" style={{ width: '56px', height: '56px', fontSize: '1rem' }}>
              دکتر
            </div>
            <div>
              <div style={{ fontWeight: '700', fontSize: 'var(--font-size-base)' }}>
                دکتر سارا فرهادی — متخصص قلب و عروق
              </div>
              <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
                چهارشنبه ۱۶ اسفند ۱۴۰۲ — ساعت ۱۰:۳۰ صبح (ویزیت حضوری)
              </div>
              <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
                مکان: درمانگاه مرکزی طبقه ۲ اتاق ۲۰۴
              </div>
            </div>
          </div>
          <div style={{ display: 'flex', gap: '8px' }}>
            <WireframeButton variant="secondary" onClick={() => onNavigate('appointment-summary')}>
              مشاهده جزئیات نوبت
            </WireframeButton>
            <WireframeButton variant="outline" onClick={() => onNavigate('doctors-list')}>
              تغییر یا رزرو نوبت جدید
            </WireframeButton>
          </div>
        </WireframeCard>

        <WireframeCard title="ارزیابی هوشمند علائم" tag="راهنمای اولیه">
          <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginBottom: '16px' }}>
            در صورت بروز علائم جدید مانند سردرد، سرگیجه یا تب، می‌توانید ارزیابی اولیه را تکمیل کرده و تخصص پیشنهادی را مشاهده نمایید.
          </p>
          <div className="wf-disclaimer-box" style={{ padding: '8px 12px', fontSize: 'var(--font-size-xs)' }}>
            صرفاً راهنمای اطلاع‌رسانی است و تشخیص پزشکی تلقی نمی‌شود.
          </div>
          <WireframeButton
            variant="outline"
            fullWidth
            onClick={() => onNavigate('initial-assessment')}
          >
            شروع ارزیابی علائم
          </WireframeButton>
        </WireframeCard>
      </div>
    </div>
  );
}
