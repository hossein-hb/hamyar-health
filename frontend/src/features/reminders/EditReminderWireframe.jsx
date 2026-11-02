import React, { useState } from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeInput
} from '../../components/common';

/**
 * B1-09: B. Edit Reminder Wireframe
 * Features:
 * - Identical structure to creation form
 * - Existing reminder data pre-filled in all inputs
 * - Explicit «ذخیره تغییرات» and «انصراف» actions
 */
export default function EditReminderWireframe({ onNavigate }) {
  const [formData, setFormData] = useState({
    title: 'قرص متفورمین ۵۰۰ میلی‌گرم',
    description: 'همراه با صبحانه و یک لیوان آب کامل مصرف شود. در صورت احساس سرگیجه گزارش شود.',
    date: '۱۴۰۲/۱۲/۱۴',
    time: '۰۸:۳۰',
    repetition: 'روزانه',
    alertType: 'صوتی و اعلان گوشی'
  });

  const handleChange = (e) => {
    const { name, value } = e.target;
    setFormData((prev) => ({ ...prev, [name]: value }));
  };

  const handleSave = (e) => {
    e.preventDefault();
    alert('تغییرات یادآور ذخیره شد (شبیه‌سازی وایرفریم).');
    onNavigate('patient-dashboard');
  };

  return (
    <div className="wf-reminder-edit" aria-label="ویرایش یادآور">
      <WireframePageTitle
        title="ویرایش یادآور دارویی"
        subtitle="ویرایش مقادیر ثبت‌شده برای یادآور انتخابی"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>داشبورد</a> » ویرایش یادآور
          </span>
        }
        action={
          <WireframeButton variant="outline" onClick={() => onNavigate('patient-dashboard')}>
            انصراف
          </WireframeButton>
        }
      />

      <form onSubmit={handleSave}>
        <WireframeCard title="فرم ویرایش یادآور" tag="شناسه یادآور: REM-1042">
          <WireframeInput
            label="عنوان یادآور"
            name="title"
            value={formData.title}
            onChange={handleChange}
            hint="عنوان دارو یا کار مراقبتی"
            required
          />

          <WireframeInput
            type="textarea"
            label="دستورالعمل و توضیحات مصرف"
            name="description"
            value={formData.description}
            onChange={handleChange}
            hint="توضیحات تکمیلی یا دستور پزشک"
            rows={3}
          />

          <div className="wf-grid-2">
            <WireframeInput
              type="text"
              label="تاریخ شروع"
              name="date"
              value={formData.date}
              onChange={handleChange}
              hint="تاریخ شروع دوره"
              required
            />

            <WireframeInput
              type="text"
              label="ساعت یادآوری"
              name="time"
              value={formData.time}
              onChange={handleChange}
              hint="ساعت اعلام هشدار"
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
              options={[
                { value: 'بدون تکرار', label: 'بدون تکرار (یک‌باره)' },
                { value: 'روزانه', label: 'هر روز (روزانه یک بار)' },
                { value: 'هر ۱۲ ساعت', label: 'هر ۱۲ ساعت (دو بار در روز)' },
                { value: 'هر ۸ ساعت', label: 'هر ۸ ساعت (سه بار در روز)' },
                { value: 'هفتگی', label: 'هفتگی (یک روز در هفته)' }
              ]}
            />

            <WireframeInput
              type="select"
              label="روش هشدار"
              name="alertType"
              value={formData.alertType}
              onChange={handleChange}
              options={[
                { value: 'صوتی و اعلان گوشی', label: 'صدای زنگ بلند و اعلان در برنامه' },
                { value: 'پیامک صوتی خودکار', label: 'تماس تلفنی خودکار' },
                { value: 'پیامک متنی', label: 'ارسال پیامک متنی (SMS)' }
              ]}
            />
          </div>

          <div className="wf-actions-bar">
            <WireframeButton type="submit" variant="primary" size="lg">
              ذخیره تغییرات
            </WireframeButton>

            <WireframeButton
              variant="outline"
              size="lg"
              onClick={() => onNavigate('patient-dashboard')}
            >
              انصراف و بازگشت
            </WireframeButton>

            <WireframeButton
              variant="danger"
              size="lg"
              onClick={() => {
                if (confirm('آیا از حذف این یادآور اطمینان دارید؟')) {
                  onNavigate('patient-dashboard');
                }
              }}
              style={{ marginRight: 'auto' }}
            >
              حذف یادآور
            </WireframeButton>
          </div>
        </WireframeCard>
      </form>
    </div>
  );
}
