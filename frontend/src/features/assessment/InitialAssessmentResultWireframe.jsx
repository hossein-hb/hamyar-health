import React from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeSection
} from '../../components/common';

/**
 * B1-10: F. Initial Assessment Result Wireframe
 * Features:
 * - Assessment result summary
 * - Suggested next step (e.g. recommend specialty: Cardiology)
 * - Clear visual distinction between informational guidance and medical diagnosis
 * - Mandatory exact disclaimer:
 *   «این ارزیابی صرفاً جهت اطلاعرسانی اولیه است و تشخیص پزشکی محسوب نمیشود. برای بررسی دقیقتر با پزشک مشورت کنید.»
 * - Navigation to book with recommended specialist
 */
export default function InitialAssessmentResultWireframe({
  onNavigate,
  symptomsData
}) {
  const data = symptomsData || {
    mainComplaint: 'احساس تپش قلب و سرگیجه خفیف هنگام ایستادن',
    duration: 'حدود ۳ روز اخیر',
    severity: 'متوسط',
    bloodPressureHistory: 'بله، سابقه فشار خون بالا دارم'
  };

  return (
    <div className="wf-initial-assessment-result" aria-label="نتیجه ارزیابی اولیه">
      <WireframePageTitle
        title="نتیجه ارزیابی اولیه علائم"
        subtitle="راهنمای اطلاعاتی اولیه جهت انتخاب تخصص مناسب و اقدامات مراقبتی"
        badge="صرفاً راهنمای اطلاع‌رسانی"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>داشبورد</a> » <a onClick={() => onNavigate('initial-assessment')}>ارزیابی علائم</a> » نتیجه ارزیابی
          </span>
        }
        action={
          <WireframeButton variant="outline" onClick={() => onNavigate('patient-dashboard')}>
            بازگشت به خانه
          </WireframeButton>
        }
      />

      {/* Mandatory Exact Disclaimer Callout */}
      <div
        className="wf-disclaimer-box"
        role="alert"
        style={{
          border: '3px solid #18181b',
          backgroundColor: '#f3f4f6',
          padding: '16px 20px',
          fontSize: 'var(--font-size-lg)',
          fontWeight: '700',
          lineHeight: '1.8'
        }}
      >
        <div style={{ marginBottom: '6px', fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)' }}>
          [بیانیه رسمی سلب مسئولیت پزشکی سامانه همیار]
        </div>
        «این ارزیابی صرفاً جهت اطلاعرسانی اولیه است و تشخیص پزشکی محسوب نمیشود. برای بررسی دقیقتر با پزشک مشورت کنید.»
      </div>

      {/* Distinction Header: Informational Guidance vs Medical Diagnosis */}
      <div
        style={{
          border: '2px solid var(--color-border)',
          backgroundColor: '#ffffff',
          padding: '14px 18px',
          marginBottom: '20px',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          flexWrap: 'wrap',
          gap: '12px'
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
          <span className="wf-tag wf-tag-active">نوع خروجی: راهنمای تریاژ اولیه</span>
          <span style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
            این سامانه نسخه یا تشخیص قطعی بیماری صادر نمی‌کند.
          </span>
        </div>
        <div style={{ fontSize: 'var(--font-size-xs)', fontWeight: 'bold' }}>
          سطح پایش: غیرتشخیصی (Informational Only)
        </div>
      </div>

      {/* 1. Assessment Result Summary */}
      <WireframeCard title="۱. خلاصه علائم ارائه‌شده توسط شما" tag="گزارش شرح‌حال">
        <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '1px solid var(--color-border-light)', paddingBottom: '6px' }}>
            <span style={{ color: 'var(--color-text-muted)' }}>شکایت بالینی:</span>
            <span style={{ fontWeight: '700' }}>{data.mainComplaint}</span>
          </div>

          <div style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '1px solid var(--color-border-light)', paddingBottom: '6px' }}>
            <span style={{ color: 'var(--color-text-muted)' }}>مدت زمان بروز علائم:</span>
            <span style={{ fontWeight: '700' }}>{data.duration}</span>
          </div>

          <div style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '1px solid var(--color-border-light)', paddingBottom: '6px' }}>
            <span style={{ color: 'var(--color-text-muted)' }}>شدت گزارش‌شده:</span>
            <span style={{ fontWeight: '700' }}>{data.severity}</span>
          </div>

          <div style={{ display: 'flex', justifyContent: 'space-between' }}>
            <span style={{ color: 'var(--color-text-muted)' }}>سابقه بیماری‌های زمینه‌ای:</span>
            <span style={{ fontWeight: '700' }}>{data.bloodPressureHistory}</span>
          </div>
        </div>
      </WireframeCard>

      {/* 2. Suggested Next Step */}
      <WireframeCard title="۲. اقدام پیشنهادی بعدی (Suggested Next Step)" highlight tag="توصیه اولویت‌دار">
        <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
          <div style={{ display: 'flex', alignItems: 'flex-start', gap: '14px' }}>
            <div
              style={{
                width: '48px',
                height: '48px',
                border: '2px solid #18181b',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                fontWeight: 'bold',
                fontSize: '1.25rem'
              }}
            >
              [➔]
            </div>

            <div>
              <div style={{ fontSize: 'var(--font-size-lg)', fontWeight: '800' }}>
                پیشنهاد مراجعه به: «متخصص بیماری‌های قلب و عروق»
              </div>
              <p style={{ fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                با توجه به تپش قلب مداوم به همراه سابقه فشار خون و سرگیجه موقعیتی، توصیه می‌شود در اولین فرصت جهت نوار قلب (ECG) و پایش بالینی توسط متخصص قلب ویزیت شوید.
              </p>
            </div>
          </div>

          {/* Action to schedule appointment */}
          <div
            style={{
              backgroundColor: 'var(--color-surface-subtle)',
              border: '2px solid var(--color-border)',
              padding: '16px',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              flexWrap: 'wrap',
              gap: '12px',
              marginTop: '8px'
            }}
          >
            <div>
              <div style={{ fontWeight: 'bold' }}>پزشکان متخصص قلب همیار سلامت آماده ویزیت هستند:</div>
              <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
                نزدیک‌ترین نوبت آزاد: فردا چهارشنبه ساعت ۱۰:۳۰ (دکتر سارا فرهادی)
              </div>
            </div>

            <WireframeButton
              variant="primary"
              size="lg"
              onClick={() => onNavigate('doctors-list')}
            >
              رزرو نوبت با متخصص قلب »
            </WireframeButton>
          </div>
        </div>
      </WireframeCard>

      {/* 3. General Self-Care Reminders */}
      <WireframeCard title="۳. توصیه‌های مراقبتی احتیاطی در منزل">
        <ul style={{ paddingRight: '20px', lineHeight: '2' }}>
          <li>از تغییر وضعیت ناگهانی از حالت خوابیده به نشسته یا ایستاده پرهیز کنید.</li>
          <li>آب کافی بنوشید و از مصرف دخانیات و کافئین غلیظ تا زمان معاینه خودداری نمایید.</li>
          <li>داروهای فشار خون قبلی خود را طبق دستور پزشک مصرف نموده و سر خود قطع نکنید.</li>
        </ul>
      </WireframeCard>

      {/* Bottom Action Bar */}
      <div className="wf-actions-bar">
        <WireframeButton
          variant="primary"
          size="lg"
          onClick={() => onNavigate('doctors-list')}
        >
          رزرو نوبت پزشک
        </WireframeButton>

        <WireframeButton
          variant="outline"
          size="lg"
          onClick={() => onNavigate('initial-assessment')}
        >
          ارزیابی مجدد علائم
        </WireframeButton>

        <WireframeButton
          variant="secondary"
          size="lg"
          onClick={() => onNavigate('patient-dashboard')}
        >
          بازگشت به داشبورد
        </WireframeButton>
      </div>
    </div>
  );
}
