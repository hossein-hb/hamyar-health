import React, { useState } from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeInput,
  WireframeSection
} from '../../components/common';

/**
 * B1-09: A. Create Reminder Wireframe
 * Fields:
 * - Reminder title
 * - Description / instructions
 * - Date
 * - Time
 * - Reminder repetition
 * - Save and cancel actions
 * Also allows simulating draft confirmation flow
 */
export default function CreateReminderWireframe({ onNavigate }) {
  const [formData, setFormData] = useState({
    title: '',
    description: '',
    date: '1402-12-15',
    time: '09:00',
    repetition: 'روزانه',
    notifyContact: true
  });

  const handleChange = (e) => {
    const { name, value } = e.target;
    setFormData((prev) => ({ ...prev, [name]: value }));
  };

  const handleSave = (e) => {
    e.preventDefault();
    // Navigate to draft confirmation flow
    onNavigate('reminder-draft-confirm');
  };

  return (
    <div className="wf-reminder-create" aria-label="ایجاد یادآور جدید">
      <WireframePageTitle
        title="ایجاد یادآور جدید"
        subtitle="فرم ثبت یادآوری داروها، معاینات و فعالیت‌های درمانی روزانه"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>داشبورد</a> » یادآور جدید
          </span>
        }
        action={
          <WireframeButton variant="outline" onClick={() => onNavigate('patient-dashboard')}>
            انصراف و بازگشت
          </WireframeButton>
        }
      />

      <form onSubmit={handleSave}>
        <WireframeCard title="مشخصات یادآور" tag="فرم ورود اطلاعات">
          {/* Quick AI / Voice Simulation Helper */}
          <div
            style={{
              border: '2px dashed var(--color-border)',
              backgroundColor: 'var(--color-surface-subtle)',
              padding: '12px 16px',
              marginBottom: '20px',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              flexWrap: 'wrap',
              gap: '10px'
            }}
          >
            <div>
              <div style={{ fontWeight: '700', fontSize: 'var(--font-size-base)' }}>
                [🎙️] ثبت سریع از طریق گفتار یا متن هوشمند (آزمایشی)
              </div>
              <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
                «فردا صبح ساعت ۹ یادم بنداز قرص فشار بخورم»
              </div>
            </div>
            <WireframeButton
              variant="outline"
              onClick={() => onNavigate('reminder-draft-confirm')}
            >
              مشاهده پیش‌نویس استخراج‌شده
            </WireframeButton>
          </div>

          {/* Form Fields */}
          <WireframeInput
            label="عنوان یادآور"
            name="title"
            value={formData.title}
            onChange={handleChange}
            placeholder="مثال: قرص آتورواستاتین ۲۰ (یا نوبت فیزیوتراپی)"
            hint="عنوان دارو یا کار مراقبتی را بنویسید"
            required
          />

          <WireframeInput
            type="textarea"
            label="دستورالعمل و توضیحات مصرف"
            name="description"
            value={formData.description}
            onChange={handleChange}
            placeholder="مثال: بعد از شام همراه با آب فراوان میل شود. در صورت فراموشی بلافاصله مصرف شود."
            hint="توضیحات تکمیلی پزشک یا توصیه‌های مراقبتی"
            rows={3}
          />

          <div className="wf-grid-2">
            <WireframeInput
              type="text"
              label="تاریخ شروع یادآوری"
              name="date"
              value={formData.date}
              onChange={handleChange}
              placeholder="۱۴۰۲/۱۲/۱۵"
              hint="تاریخ به صورت سال/ماه/روز"
              required
            />

            <WireframeInput
              type="text"
              label="ساعت یادآوری"
              name="time"
              value={formData.time}
              onChange={handleChange}
              placeholder="۰۹:۰۰"
              hint="ساعت زنگ هشدار یا ارسال پیامک"
              required
            />
          </div>

          <div className="wf-grid-2">
            <WireframeInput
              type="select"
              label="تکرار یادآور"
              name="repetition"
              value={formData.repetition}
              onChange={handleChange}
              hint="دوره زمانی تکرار این اعلان"
              options={[
                { value: 'بدون تکرار', label: 'بدون تکرار (یک‌باره)' },
                { value: 'روزانه', label: 'هر روز (روزانه یک بار)' },
                { value: 'هر ۱۲ ساعت', label: 'هر ۱۲ ساعت (دو بار در روز)' },
                { value: 'هر ۸ ساعت', label: 'هر ۸ ساعت (سه بار در روز)' },
                { value: 'هفتگی', label: 'هفتگی (یک روز در هفته)' },
                { value: 'ماهانه', label: 'ماهانه' }
              ]}
            />

            <WireframeInput
              type="select"
              label="روش هشدار و اعلان"
              name="alertType"
              hint="شیوه اعلام هشدار در زمان مقرر"
              options={[
                { value: 'صوتی و اعلان گوشی', label: 'صدای زنگ بلند و اعلان در برنامه' },
                { value: 'پیامک صوتی خودکار', label: 'تماس تلفنی خودکار (مناسب سالمندان)' },
                { value: 'پیامک متنی', label: 'ارسال پیامک متنی (SMS)' }
              ]}
            />
          </div>

          {/* Form Actions */}
          <div className="wf-actions-bar">
            <WireframeButton type="submit" variant="primary" size="lg">
              ذخیره و پیش‌نمایش تأیید نهایی
            </WireframeButton>
            <WireframeButton
              variant="outline"
              size="lg"
              onClick={() => onNavigate('patient-dashboard')}
            >
              انصراف و لغو
            </WireframeButton>
          </div>
        </WireframeCard>
      </form>
    </div>
  );
}
