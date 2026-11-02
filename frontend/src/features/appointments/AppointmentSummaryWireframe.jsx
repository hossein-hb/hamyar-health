import React from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeSection
} from '../../components/common';

/**
 * B1-10: E. Appointment Summary Wireframe
 * Features:
 * - Complete summary of doctor information
 * - Date and time of appointment
 * - Session type (حضوری / مجازی)
 * - Address placeholder for in-person visits
 * - Meeting link/instructions placeholder for virtual visits
 * - Confirm and cancel actions
 */
export default function AppointmentSummaryWireframe({
  onNavigate,
  bookingDetails
}) {
  const details = bookingDetails || {
    doctor: {
      name: 'دکتر سارا فرهادی',
      specialty: 'متخصص بیماری‌های قلب و عروق',
      medicalCode: '۸۴۹۲۳',
      hospital: 'مرکز قلب تهران — کلینیک همیار'
    },
    sessionType: 'حضوری',
    date: 'چهارشنبه ۱۶ اسفند ۱۴۰۲',
    time: '۱۰:۳۰ صبح',
    notes: 'کنترل فشار خون و بررسی آزمایش‌های دوره‌ای'
  };

  const isVirtual = details.sessionType === 'مجازی';

  const handleConfirm = () => {
    alert('نوبت شما با موفقیت قطعی و ثبت شد. پیامک تأیید ارسال گردید.');
    onNavigate('patient-dashboard');
  };

  return (
    <div className="wf-appointment-summary" aria-label="خلاصه و تأیید نوبت پزشک">
      <WireframePageTitle
        title="خلاصه و پیش‌نمایش نوبت ویزیت"
        subtitle="بررسی نهایی مشخصات نوبت پیش از ثبت قطعی در سامانه"
        badge="در انتظار تأیید نهایی"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>داشبورد</a> » <a onClick={() => onNavigate('doctors-list')}>پزشکان</a> » <a onClick={() => onNavigate('appointment-booking')}>رزرو</a> » خلاصه نوبت
          </span>
        }
      />

      {/* Main Details Card */}
      <WireframeCard title="مشخصات نوبت رزرو شده" highlight tag="پیش‌نویس نوبت">
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {/* Doctor Info */}
          <div style={{ borderBottom: '1px solid var(--color-border-light)', paddingBottom: '12px' }}>
            <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
              پزشک معالج:
            </div>
            <div style={{ fontSize: 'var(--font-size-xl)', fontWeight: '800', marginTop: '4px' }}>
              {details.doctor.name}
            </div>
            <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
              {details.doctor.specialty} | شماره نظام پزشکی: {details.doctor.medicalCode}
            </div>
          </div>

          {/* Time & Session Type Grid */}
          <div className="wf-grid-3">
            <div style={{ border: '2px solid var(--color-border)', padding: '12px', backgroundColor: '#f9fafb' }}>
              <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
                تاریخ ویزیت:
              </div>
              <div style={{ fontSize: 'var(--font-size-base)', fontWeight: '800', marginTop: '4px' }}>
                {details.date}
              </div>
            </div>

            <div style={{ border: '2px solid var(--color-border)', padding: '12px', backgroundColor: '#f9fafb' }}>
              <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
                ساعت شروع نوبت:
              </div>
              <div style={{ fontSize: 'var(--font-size-base)', fontWeight: '800', marginTop: '4px' }}>
                {details.time}
              </div>
            </div>

            <div style={{ border: '2px solid var(--color-border-dark)', padding: '12px', backgroundColor: '#ffffff' }}>
              <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
                شیوه برگزاری جلسه:
              </div>
              <div style={{ fontSize: 'var(--font-size-base)', fontWeight: '800', marginTop: '4px' }}>
                {details.sessionType}
              </div>
            </div>
          </div>

          {/* Location / Meeting Link Conditional Block */}
          {isVirtual ? (
            <div
              style={{
                border: '2px dashed var(--color-border-dark)',
                padding: '16px',
                backgroundColor: 'var(--color-surface-subtle)',
                borderRadius: 'var(--border-radius)'
              }}
            >
              <div style={{ fontWeight: '800', fontSize: 'var(--font-size-base)', marginBottom: '6px' }}>
                [اطلاعات اتصال به جلسه مجازی (Virtual Meeting Placeholder)]
              </div>
              <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-main)', lineHeight: 1.6 }}>
                جلسه به صورت ویدیویی و صوتی امن (WebRTC/Jitsi) در محیط سامانه برگزار می‌شود. لینک اختصاصی ورود به اتاق پزشک ۱۵ دقیقه قبل از زمان نوبت فعال شده و پیامک یادآوری حاوی لینک نیز به شماره همراه شما ارسال خواهد شد.
              </p>
              <div style={{ marginTop: '10px', fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
                شناسه جلسه امن: <code>https://hamyar.health/meet/room-v742-sec</code>
              </div>
            </div>
          ) : (
            <div
              style={{
                border: '2px solid var(--color-border)',
                padding: '16px',
                backgroundColor: 'var(--color-surface-subtle)',
                borderRadius: 'var(--border-radius)'
              }}
            >
              <div style={{ fontWeight: '800', fontSize: 'var(--font-size-base)', marginBottom: '6px' }}>
                [آدرس و مشخصات مراجعه حضوری (Address Placeholder)]
              </div>
              <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-main)', lineHeight: 1.6 }}>
                تهران، خیابان ولیعصر، بالاتر از تقاطع فاطمی، نبش کوچه پزشکان، درمانگاه جامع همیار سلامت، طبقه دوم، اتاق معاینه شماره ۲۰۴.
              </p>
              <div style={{ marginTop: '8px', fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
                توصیه: لطفاً ۱۵ دقیقه پیش از زمان اعلام‌شده جهت تشکیل پرونده فیزیکی در محل کلینیک حضور داشته باشید.
              </div>
            </div>
          )}

          {/* Patient Details */}
          <div style={{ borderTop: '1px solid var(--color-border-light)', paddingTop: '12px' }}>
            <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
              مشخصات بیمار:
            </div>
            <div style={{ fontWeight: '700', marginTop: '4px' }}>
              احمد رضایی (کد ملی: ۰۰۱۲۳۴۵۶۷۸ — تلفن همراه: ۰۹۱۲۳۴۵۶۷۸۹)
            </div>
            {details.notes && (
              <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                یادداشت برای پزشک: {details.notes}
              </div>
            )}
          </div>
        </div>

        {/* Confirmation & Cancellation Actions */}
        <div className="wf-actions-bar" style={{ marginTop: '24px' }}>
          <WireframeButton
            variant="primary"
            size="lg"
            onClick={handleConfirm}
            style={{ minWidth: '220px' }}
          >
            ✓ تأیید نهایی و ثبت قطعی نوبت
          </WireframeButton>

          <WireframeButton
            variant="outline"
            size="lg"
            onClick={() => onNavigate('appointment-booking')}
          >
            ✏ ویرایش مشخصات نوبت
          </WireframeButton>

          <WireframeButton
            variant="secondary"
            size="lg"
            onClick={() => onNavigate('doctors-list')}
          >
            ✕ انصراف و بازگشت
          </WireframeButton>
        </div>
      </WireframeCard>
    </div>
  );
}
