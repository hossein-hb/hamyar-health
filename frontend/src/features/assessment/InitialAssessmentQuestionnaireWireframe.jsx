import React, { useState } from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeInput,
  WireframeSection
} from '../../components/common';

/**
 * Initial Assessment Questionnaire Wireframe
 * Input questionnaire for patient symptom self-reporting
 */
export default function InitialAssessmentQuestionnaireWireframe({ onNavigate, onSubmitSymptoms }) {
  const [symptoms, setSymptoms] = useState({
    mainComplaint: 'احساس تپش قلب و سرگیجه خفیف هنگام ایستادن',
    duration: 'حدود ۳ روز اخیر',
    severity: 'متوسط',
    hasFever: 'خیر',
    hasChestPain: 'خیر (فقط تپش قلب)',
    bloodPressureHistory: 'بله، سابقه فشار خون بالا دارم'
  });

  const handleChange = (e) => {
    const { name, value } = e.target;
    setSymptoms((prev) => ({ ...prev, [name]: value }));
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    if (onSubmitSymptoms) onSubmitSymptoms(symptoms);
    onNavigate('assessment-result');
  };

  return (
    <div className="wf-initial-assessment-form" aria-label="پرسشنامه ارزیابی اولیه علائم">
      <WireframePageTitle
        title="ارزیابی اولیه علائم بالینی (سؤالات)"
        subtitle="پاسخ به سؤالات ساده جهت راهنمایی و پیشنهاد تخصص پزشکی مناسب"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>داشبورد</a> » ارزیابی علائم
          </span>
        }
        action={
          <WireframeButton variant="outline" onClick={() => onNavigate('patient-dashboard')}>
            انصراف و بازگشت
          </WireframeButton>
        }
      />

      {/* Non-Diagnostic Disclaimer Banner */}
      <div className="wf-disclaimer-box" role="alert">
        <strong>سلب مسئولیت پزشکی:</strong> این فرم صرفاً جهت دسته‌بندی و راهنمایی اولیه شما به پزشک مربوطه طراحی شده و تشخیص درمانی به حساب نمی‌آید.
      </div>

      <form onSubmit={handleSubmit}>
        <WireframeCard title="ثبت شرح‌حال و علائم" highlight>
          <WireframeInput
            type="textarea"
            label="۱. علامت یا مشکل اصلی شما چیست؟"
            name="mainComplaint"
            value={symptoms.mainComplaint}
            onChange={handleChange}
            placeholder="علائم خود را شرح دهید..."
            hint="هر آنچه احساس می‌کنید را به زبان ساده بنویسید"
            required
            rows={3}
          />

          <div className="wf-grid-2">
            <WireframeInput
              label="۲. از چه زمانی این علائم آغاز شده است؟"
              name="duration"
              value={symptoms.duration}
              onChange={handleChange}
              placeholder="مثال: از دیروز بعد از ظهر..."
              required
            />

            <WireframeInput
              type="select"
              label="۳. شدت علائم از نظر شما چگونه است؟"
              name="severity"
              value={symptoms.severity}
              onChange={handleChange}
              options={[
                'خفیف (قابل تحمل بدون اختلال در کارهای روزمره)',
                'متوسط (ایجاد اختلال در فعالیت‌های عادی)',
                'شدید (غیرقابل تحمل و ناتوان‌کننده)'
              ]}
            />
          </div>

          <div className="wf-grid-2">
            <WireframeInput
              type="select"
              label="۴. آیا تنگی نفس شدید یا درد حاد قفسه سینه دارید؟"
              name="hasChestPain"
              value={symptoms.hasChestPain}
              onChange={handleChange}
              options={[
                'خیر (فقط تپش قلب)',
                'بله، احساس فشار در قفسه سینه دارم'
              ]}
            />

            <WireframeInput
              label="۵. سابقه بیماری زمینه‌ای (قلبی، دیابت، فشار خون)"
              name="bloodPressureHistory"
              value={symptoms.bloodPressureHistory}
              onChange={handleChange}
              placeholder="سوابق بیماری‌های شناخته‌شده خود را بنویسید"
            />
          </div>

          {/* Emergency Redirect Callout */}
          <div
            style={{
              border: '2px dashed var(--color-border-dark)',
              padding: '14px',
              backgroundColor: '#f3f4f6',
              marginTop: '16px',
              borderRadius: 'var(--border-radius)'
            }}
          >
            <strong>هشدار شرایط اورژانسی:</strong> در صورت بروز نشانه‌های سکته قلبی یا مغزی، کاهش سطح هوشیاری، تشنج یا ناتوانی در تنفس، سریعاً با اورژانس ۱۱۵ تماس حاصل فرمایید.
          </div>

          {/* Submit Action */}
          <div className="wf-actions-bar">
            <WireframeButton type="submit" variant="primary" size="lg">
              تحلیل و مشاهده نتیجه ارزیابی اولیه »
            </WireframeButton>
            <WireframeButton
              variant="outline"
              size="lg"
              onClick={() => onNavigate('patient-dashboard')}
            >
              انصراف
            </WireframeButton>
          </div>
        </WireframeCard>
      </form>
    </div>
  );
}
