import React from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeSection
} from '../../components/common';

import { reminderService } from '../../services/reminderService';

/**
 * B1-09: C. Reminder Draft Confirmation Wireframe
 * Features:
 * - Displays a proposed reminder extracted from AI text/voice
 * - Shows extracted title, date, time, and repetition
 * - User must explicitly confirm before it is saved
 * - Explicit «تأیید» (Confirm), «ویرایش» (Edit), and «لغو» (Cancel) actions
 */
export default function ReminderDraftConfirmationWireframe({ onNavigate }) {
  const proposedReminder = {
    originalInput: '«فردا صبح ساعت ۸:۳۰ یادم بنداز کپسول امپرازول ۲۰ رو قبل از صبحانه بخورم»',
    extractedTitle: 'مصرف کپسول امپرازول ۲۰ میلی‌گرم',
    extractedDate: '۱۴۰۲/۱۲/۱۵',
    extractedTime: '08:30',
    extractedRepetition: 'روزانه',
    extractedAlert: 'صوتی و اعلان گوشی',
    confidenceNote: 'اطلاعات با موفقیت استخراج شد. لطفاً صحت موارد را بازبینی نمایید.'
  };

  const handleConfirm = () => {
    reminderService.create({
      title: proposedReminder.extractedTitle,
      date: proposedReminder.extractedDate,
      time: proposedReminder.extractedTime,
      repetition: 'روزانه',
      isActive: true,
      category: 'دارو',
      description: 'کپسول امپرازول ۲۰ قبل از صبحانه ناشتا',
      alertType: proposedReminder.extractedAlert,
      notifyContact: true
    });
    onNavigate('reminders-list');
  };

  return (
    <div className="wf-reminder-draft-confirm" aria-label="تأیید پیش‌نویس یادآور">
      <WireframePageTitle
        title="تأیید پیش‌نویس یادآور پیشنهادی"
        subtitle="بررسی و تأیید نهایی اطلاعات استخراج‌شده پیش از ذخیره‌سازی در سامانه"
        badge="نیازمند تأیید صریح کاربر"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>داشبورد</a> » <a onClick={() => onNavigate('reminder-create')}>یادآور جدید</a> » تأیید پیش‌نویس
          </span>
        }
      />

      {/* Mandatory safety callout */}
      <div className="wf-disclaimer-box" role="note">
        <strong>قانون ایمنی سامانه:</strong> هیچ یادآوری بدون تأیید مستقیم و آگاهانه شما در سیستم ثبت نمی‌شود. لطفاً اطلاعات استخراج‌شده زیر را با دقت بررسی کرده و در صورت صحت، دکمه «تأیید و ذخیره یادآور» را لمس کنید.
      </div>

      {/* User Input Reference */}
      <WireframeCard title="درخواست اولیه ثبت‌شده" tag="ورودی کاربر">
        <div style={{ backgroundColor: 'var(--color-surface-subtle)', padding: '12px', border: '1px solid var(--color-border)' }}>
          <span style={{ fontWeight: 'bold' }}>متن ورودی صوتی / نوشتاری: </span>
          <span>{proposedReminder.originalInput}</span>
        </div>
      </WireframeCard>

      {/* Extracted Proposed Reminder Details */}
      <WireframeCard title="اطلاعات استخراج‌شده برای یادآور پیشنهادی" highlight tag="پیش‌نویس آماده تأیید">
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {/* Title */}
          <div style={{ borderBottom: '1px solid var(--color-border-light)', paddingBottom: '12px' }}>
            <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
              عنوان استخراج‌شده:
            </div>
            <div style={{ fontSize: 'var(--font-size-xl)', fontWeight: '800', marginTop: '4px' }}>
              {proposedReminder.extractedTitle}
            </div>
          </div>

          {/* Date & Time Grid */}
          <div className="wf-grid-2">
            <div style={{ border: '2px solid var(--color-border-dark)', padding: '12px', backgroundColor: '#f9fafb' }}>
              <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
                تاریخ استخراج‌شده:
              </div>
              <div style={{ fontSize: 'var(--font-size-lg)', fontWeight: '700', marginTop: '4px' }}>
                {proposedReminder.extractedDate}
              </div>
            </div>

            <div style={{ border: '2px solid var(--color-border-dark)', padding: '12px', backgroundColor: '#f9fafb' }}>
              <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
                ساعت استخراج‌شده:
              </div>
              <div style={{ fontSize: 'var(--font-size-lg)', fontWeight: '700', marginTop: '4px' }}>
                {proposedReminder.extractedTime}
              </div>
            </div>
          </div>

          {/* Repetition & Alert */}
          <div className="wf-grid-2">
            <div>
              <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
                تکرار استخراج‌شده:
              </div>
              <div style={{ fontSize: 'var(--font-size-base)', fontWeight: '600', marginTop: '4px' }}>
                {proposedReminder.extractedRepetition}
              </div>
            </div>

            <div>
              <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
                روش اطلاع‌رسانی:
              </div>
              <div style={{ fontSize: 'var(--font-size-base)', fontWeight: '600', marginTop: '4px' }}>
                {proposedReminder.extractedAlert}
              </div>
            </div>
          </div>
        </div>

        {/* Explicit Confirmation Actions */}
        <div className="wf-actions-bar" style={{ marginTop: '24px' }}>
          <WireframeButton
            variant="primary"
            size="lg"
            onClick={handleConfirm}
            style={{ minWidth: '220px' }}
          >
            ✓ تأیید و ذخیره یادآور
          </WireframeButton>

          <WireframeButton
            variant="outline"
            size="lg"
            onClick={() => onNavigate('reminder-edit')}
          >
            ✏ ویرایش جزئیات پیش‌نویس
          </WireframeButton>

          <WireframeButton
            variant="secondary"
            size="lg"
            onClick={() => onNavigate('patient-dashboard')}
          >
            ✕ انصراف و لغو پیش‌نویس
          </WireframeButton>
        </div>
      </WireframeCard>
    </div>
  );
}
