import React from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeInput,
  WireframeSection
} from '../../components/common';

/**
 * Settings Wireframe
 * Accessible settings screen for font size, emergency contacts, notifications, and mode
 */
export default function SettingsWireframe({ onNavigate, role = 'patient' }) {
  return (
    <div className="wf-settings" aria-label="تنظیمات سامانه">
      <WireframePageTitle
        title="تنظیمات حساب کاربری و سامانه"
        subtitle="شخصی‌سازی اعلان‌ها، اندازه قلم و شماره‌های اضطراری"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate(role === 'doctor' ? 'doctor-dashboard' : 'patient-dashboard')}>
              خانه
            </a> » تنظیمات
          </span>
        }
        action={
          <WireframeButton
            variant="outline"
            onClick={() => onNavigate(role === 'doctor' ? 'doctor-dashboard' : 'patient-dashboard')}
          >
            بازگشت
          </WireframeButton>
        }
      />

      {/* Accessibility / Elderly mode settings */}
      <WireframeSection title="دسترسی‌پذیری و نمایش">
        <WireframeCard title="اندازه متون و حالت سالمندان" highlight>
          <div className="wf-grid-2">
            <WireframeInput
              type="select"
              label="اندازه قلم کلی سامانه"
              hint="تنظیم درشتی خطوط برای خوانایی بهتر"
              options={[
                'بزرگ (پیش‌فرض سالمندان — ۱۸ پیکسل)',
                'خیلی بزرگ (درشت‌نمایی ویژه — ۲۲ پیکسل)',
                'متوسط و استاندارد وب (۱۶ پیکسل)'
              ]}
            />

            <WireframeInput
              type="select"
              label="حالت ساده‌سازی رابط کاربری (Elderly Mode)"
              hint="پنهان کردن گزینه‌های فرعی و تمرکز بر یادآورهای دارویی"
              options={[
                'فعال (حالت فوق‌ساده با دکمه‌های بزرگ)',
                'غیرفعال (حالت استاندارد)'
              ]}
            />
          </div>
        </WireframeCard>
      </WireframeSection>

      {/* Emergency Contact & Notifications */}
      <WireframeSection title="اعلان‌ها و مخاطب اضطراری">
        <WireframeCard title="شماره تماس همراه یا مراقب">
          <div className="wf-grid-2">
            <WireframeInput
              label="نام مخاطب اضطراری"
              value="علی رضایی (فرزند)"
              hint="دریافت‌کننده پیامک‌های هشدار در صورت عدم تایید دارو"
            />

            <WireframeInput
              label="شماره تلفن همراه مخاطب"
              value="۰۹۱۲۹۸۷۶۵۴۳"
              hint="شماره همراه معتبر ۱۱ رقمی"
            />
          </div>

          <div style={{ marginTop: '12px' }}>
            <WireframeInput
              type="select"
              label="ارسال هشدار به مخاطب در صورت فراموشی دارو"
              options={[
                'پس از ۳۰ دقیقه عدم پاسخ به یادآور',
                'پس از ۴۵ دقیقه عدم پاسخ',
                'غیرفعال'
              ]}
            />
          </div>
        </WireframeCard>
      </WireframeSection>

      <div className="wf-actions-bar">
        <WireframeButton
          variant="primary"
          size="lg"
          onClick={() => {
            alert('تنظیمات با موفقیت ذخیره گردید.');
            onNavigate(role === 'doctor' ? 'doctor-dashboard' : 'patient-dashboard');
          }}
        >
          ذخیره تغییرات
        </WireframeButton>

        <WireframeButton
          variant="outline"
          size="lg"
          onClick={() => onNavigate(role === 'doctor' ? 'doctor-dashboard' : 'patient-dashboard')}
        >
          انصراف
        </WireframeButton>
      </div>
    </div>
  );
}
