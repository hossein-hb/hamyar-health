import React from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeSection
} from '../../components/common';

/**
 * B1-10: A. Doctor Dashboard Wireframe
 * Features:
 * - Doctor profile information
 * - Overview stats of appointments
 * - Upcoming appointments list with virtual / in-person distinctions
 * - Navigation to availability management
 */
export default function DoctorDashboardWireframe({ onNavigate }) {
  const upcomingAppointments = [
    {
      id: 'APT-101',
      time: '۱۰:۰۰ صبح',
      patientName: 'احمد رضایی (۷۲ ساله)',
      sessionType: 'حضوری',
      reason: 'ویزیت دوره‌ای کنترل فشار خون و بررسی نتیجه اکو',
      status: 'در انتظار ورود بیمار'
    },
    {
      id: 'APT-102',
      time: '۱۱:۰۰ صبح',
      patientName: 'فاطمه حسینی (۶۵ ساله)',
      sessionType: 'مجازی',
      reason: 'مشاوره آنلاین تنظیم دوز داروی آریتمی قلبی',
      status: 'آماده برقراری تماس تصویری'
    },
    {
      id: 'APT-103',
      time: '۱۲:۳۰ ظهر',
      patientName: 'محمدرضا کاظمی (۵۸ ساله)',
      sessionType: 'حضوری',
      reason: 'معاینه بعد از عمل آنژیوپلاستی',
      status: 'رزرو قطعی'
    },
    {
      id: 'APT-104',
      time: '۱۶:۰۰ عصر',
      patientName: 'مریم اکبری (۷۰ ساله)',
      sessionType: 'مجازی',
      reason: 'بررسی آزمایش چربی خون و مشاوره رژیم دارویی',
      status: 'رزرو قطعی'
    }
  ];

  return (
    <div className="wf-doctor-dashboard" aria-label="داشبورد پزشک">
      <WireframePageTitle
        title="داشبورد و میز کار پزشک"
        subtitle="مدیریت نوبت‌ها، بیماران و برنامه زمان‌بندی حضور ویزیت"
        action={
          <WireframeButton
            variant="primary"
            size="lg"
            onClick={() => onNavigate('doctor-availability')}
          >
            ⚙ مدیریت زمان‌های حضور و ساعات ویزیت
          </WireframeButton>
        }
      />

      {/* Doctor Profile Header Card */}
      <WireframeCard className="highlight" style={{ marginBottom: 'var(--spacing-lg)' }}>
        <div className="wf-flex-between" style={{ flexWrap: 'wrap' }}>
          <div style={{ display: 'flex', gap: '16px', alignItems: 'center' }}>
            <div
              className="wf-avatar-box"
              style={{ width: '64px', height: '64px', fontSize: '1.25rem' }}
            >
              پزشک
            </div>
            <div>
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                <h2 style={{ fontSize: 'var(--font-size-xl)', fontWeight: '800' }}>
                  دکتر حمید محمدی
                </h2>
                <span className="wf-tag wf-tag-active">پزشک تأییدشده</span>
                <span className="wf-tag">نظام پزشکی: ۸۴۹۲۳</span>
              </div>
              <p style={{ fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                تخصص: بیماری‌های قلب و عروق | فلوشیپ اقدامات مداخله‌ای قلب بزرگسالان
              </p>
              <p style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
                محل خدمت: کلینیک تخصصی قلب همیار سلامت — طبقه ۲، اتاق ۲۰۱
              </p>
            </div>
          </div>

          <div style={{ display: 'flex', flexDirection: 'column', gap: '6px', minWidth: '180px' }}>
            <WireframeButton
              variant="outline"
              fullWidth
              onClick={() => onNavigate('doctor-availability')}
            >
              تنظیم تقویم کاری
            </WireframeButton>
            <div style={{ fontSize: 'var(--font-size-xs)', textAlign: 'center', color: 'var(--color-text-muted)' }}>
              وضعیت پذیرش: فعال (آنلاین)
            </div>
          </div>
        </div>
      </WireframeCard>

      {/* Overview Statistics Cards */}
      <WireframeSection title="خلاصه وضعیت ویزیت‌های امروز (دوشنبه ۱۴ اسفند)">
        <div className="wf-grid-3">
          <WireframeCard style={{ textAlign: 'center' }}>
            <div style={{ fontSize: 'var(--font-size-2xl)', fontWeight: '800' }}>۴</div>
            <div style={{ fontSize: 'var(--font-size-base)', fontWeight: '700' }}>کل نوبت‌های ثبت‌شده</div>
            <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
              ۲ ویزیت حضوری | ۲ مشاوره مجازی
            </div>
          </WireframeCard>

          <WireframeCard style={{ textAlign: 'center' }}>
            <div style={{ fontSize: 'var(--font-size-2xl)', fontWeight: '800' }}>۱</div>
            <div style={{ fontSize: 'var(--font-size-base)', fontWeight: '700' }}>بیمار بعدی در صف</div>
            <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
              ساعت ۱۰:۰۰ — احمد رضایی
            </div>
          </WireframeCard>

          <WireframeCard style={{ textAlign: 'center' }}>
            <div style={{ fontSize: 'var(--font-size-2xl)', fontWeight: '800' }}>۶</div>
            <div style={{ fontSize: 'var(--font-size-base)', fontWeight: '700' }}>اسلات‌های آزاد باقی‌مانده</div>
            <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
              امکان رزرو توسط مراجعین تا ساعت ۲۰
            </div>
          </WireframeCard>
        </div>
      </WireframeSection>

      {/* Upcoming Appointments List */}
      <WireframeSection
        title="ویزیت‌های پیش‌رو"
        description="لیست بیماران نوبت‌گرفته برای جلسه حضوری یا اتاق مجازی امن"
      >
        <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
          {upcomingAppointments.map((apt) => (
            <div
              key={apt.id}
              style={{
                border: '2px solid var(--color-border)',
                backgroundColor: '#ffffff',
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
                  <div style={{ fontWeight: '800', fontSize: 'var(--font-size-base)' }}>{apt.time}</div>
                </div>

                <div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                    <span style={{ fontWeight: '700', fontSize: 'var(--font-size-lg)' }}>
                      {apt.patientName}
                    </span>
                    <span className="wf-tag">نوع: {apt.sessionType}</span>
                    <span className="wf-tag" style={{ borderStyle: 'dashed' }}>{apt.id}</span>
                  </div>
                  <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                    علت مراجعه: {apt.reason}
                  </div>
                </div>
              </div>

              <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                <div
                  style={{
                    border: '1px solid var(--color-border)',
                    padding: '6px 12px',
                    fontSize: 'var(--font-size-xs)',
                    fontWeight: 'bold',
                    backgroundColor: '#f4f4f5'
                  }}
                >
                  {apt.status}
                </div>

                {apt.sessionType === 'مجازی' ? (
                  <WireframeButton
                    variant="primary"
                    onClick={() => alert('ورود به اتاق جلسه مجازی ویزیت (شبیه‌سازی ارتباط امن)')}
                  >
                    [📹] ورود به اتاق ویزیت آنلاین
                  </WireframeButton>
                ) : (
                  <WireframeButton
                    variant="primary"
                    onClick={() => alert('ثبت ورود و تشکیل پرونده ویزیت حضوری')}
                  >
                    شروع ویزیت حضوری
                  </WireframeButton>
                )}

                <WireframeButton
                  variant="outline"
                  onClick={() => alert('مشاهده سوابق پرونده سلامت بیمار')}
                >
                  پرونده بیمار
                </WireframeButton>
              </div>
            </div>
          ))}
        </div>
      </WireframeSection>
    </div>
  );
}
