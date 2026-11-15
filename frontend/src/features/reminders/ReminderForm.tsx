import React, { useState, useEffect } from 'react';
import {
  WireframeCard,
  WireframeButton,
  WireframeInput
} from '../../components/common';
import { ReminderFormData, Reminder, RepetitionSchedule, ReminderCategory } from '../../types/reminder';

interface ReminderFormProps {
  mode: 'create' | 'edit';
  initialData?: Reminder | null;
  onSave: (data: ReminderFormData) => void;
  onCancel: () => void;
  onNavigateDraft?: () => void;
}

export default function ReminderForm({
  mode,
  initialData,
  onSave,
  onCancel,
  onNavigateDraft
}: ReminderFormProps) {
  const [formData, setFormData] = useState<ReminderFormData>({
    title: '',
    description: '',
    date: '1402/12/14',
    time: '08:30',
    repetition: 'روزانه',
    isActive: true,
    category: 'دارو',
    alertType: 'صوتی و اعلان گوشی',
    notifyContact: true
  });

  const [errors, setErrors] = useState<{ [key: string]: string }>({});
  const [successMessage, setSuccessMessage] = useState<string>('');
  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);

  useEffect(() => {
    if (initialData) {
      setFormData({
        title: initialData.title || '',
        description: initialData.description || '',
        date: initialData.date || '1402/12/14',
        time: initialData.time || '08:30',
        repetition: initialData.repetition || 'روزانه',
        isActive: initialData.isActive !== false,
        category: initialData.category || 'دارو',
        alertType: initialData.alertType || 'صوتی و اعلان گوشی',
        notifyContact: initialData.notifyContact !== false
      });
    }
  }, [initialData]);

  const validate = (): boolean => {
    const newErrors: { [key: string]: string } = {};

    // 1. Title validation
    if (!formData.title || !formData.title.trim()) {
      newErrors.title = 'لطفاً عنوان یادآور را وارد نمایید.';
    } else if (formData.title.trim().length < 3) {
      newErrors.title = 'عنوان یادآور باید حداقل ۳ نویسه باشد.';
    }

    // 2. Date validation
    if (!formData.date || !formData.date.trim()) {
      newErrors.date = 'لطفاً تاریخ شروع یادآوری را وارد نمایید.';
    } else {
      const dateRegex = /^1[34]\d{2}[/-](0?[1-9]|1[0-2])[/-](0?[1-9]|[12]\d|3[01])$/;
      if (!dateRegex.test(formData.date.trim())) {
        newErrors.date = 'قالب تاریخ نامعتبر است. لطفاً به صورت سال/ماه/روز (مثال: ۱۴۰۲/۱۲/۱۴) وارد فرمایید.';
      }
    }

    // 3. Time validation (24h format HH:MM)
    if (!formData.time || !formData.time.trim()) {
      newErrors.time = 'لطفاً ساعت یادآوری را وارد نمایید.';
    } else {
      const timeRegex = /^([01]?\d|2[0-3]):[0-5]\d$/;
      if (!timeRegex.test(formData.time.trim())) {
        newErrors.time = 'قالب ساعت نامعتبر است. لطفاً به صورت ۲۴ ساعته (مثال: ۰۸:۳۰ یا ۱۴:۱۵) وارد فرمایید.';
      }
    }

    setErrors(newErrors);
    return Object.keys(newErrors).length === 0;
  };

  const handleChange = (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>) => {
    const { name, value } = e.target;
    setFormData((prev) => ({
      ...prev,
      [name]: name === 'isActive' ? value === 'true' : value
    }));

    // Clear specific error on change
    if (errors[name]) {
      setErrors((prev) => {
        const updated = { ...prev };
        delete updated[name];
        return updated;
      });
    }
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!validate()) {
      return;
    }

    setIsSubmitting(true);
    try {
      onSave(formData);
      setSuccessMessage(
        mode === 'create'
          ? 'یادآور جدید با موفقیت ثبت و زمان‌بندی گردید.'
          : 'تغییرات یادآور با موفقیت ذخیره شد.'
      );
    } catch {
      setErrors({ form: 'خطایی در ذخیره اطلاعات رخ داد. لطفاً مجدداً تلاش نمایید.' });
      setIsSubmitting(false);
    }
  };

  return (
    <form onSubmit={handleSubmit} noValidate aria-label={mode === 'create' ? 'فرم ثبت یادآور جدید' : 'فرم ویرایش یادآور'}>
      {/* Success Notification Alert */}
      {successMessage && (
        <div
          role="status"
          aria-live="polite"
          style={{
            backgroundColor: '#f0fdf4',
            border: '2px solid #166534',
            color: '#14532d',
            padding: '16px 20px',
            borderRadius: 'var(--border-radius)',
            marginBottom: 'var(--spacing-lg)',
            fontWeight: 'bold',
            fontSize: 'var(--font-size-base)',
            display: 'flex',
            alignItems: 'center',
            gap: '10px'
          }}
        >
          <span aria-hidden="true">[✓]</span>
          <span>{successMessage}</span>
        </div>
      )}

      {/* General Form Error Alert */}
      {errors.form && (
        <div
          role="alert"
          style={{
            backgroundColor: '#fef2f2',
            border: '2px solid #991b1b',
            color: '#7f1d1d',
            padding: '16px 20px',
            borderRadius: 'var(--border-radius)',
            marginBottom: 'var(--spacing-lg)',
            fontWeight: 'bold',
            fontSize: 'var(--font-size-base)',
            display: 'flex',
            alignItems: 'center',
            gap: '10px'
          }}
        >
          <span aria-hidden="true">[✕]</span>
          <span>{errors.form}</span>
        </div>
      )}

      <WireframeCard
        title={mode === 'create' ? 'مشخصات یادآور جدید' : `ویرایش مشخصات یادآور ${initialData?.id ? `(${initialData.id})` : ''}`}
        tag={mode === 'create' ? 'فرم ورود اطلاعات' : 'فرم به‌روزرسانی'}
      >
        {/* Voice/AI Draft shortcut in create mode */}
        {mode === 'create' && onNavigateDraft && (
          <div
            style={{
              border: '2px dashed var(--color-border)',
              backgroundColor: 'var(--color-surface-subtle)',
              padding: '14px 18px',
              marginBottom: '24px',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              flexWrap: 'wrap',
              gap: '12px'
            }}
          >
            <div>
              <div style={{ fontWeight: '800', fontSize: 'var(--font-size-base)' }}>
                [🎙️] ثبت سریع از طریق گفتار یا پیش‌نویس هوشمند
              </div>
              <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                «فردا صبح ساعت ۸:۳۰ یادم بنداز قرص امپرازول رو ناشتا بخورم»
              </div>
            </div>
            <WireframeButton
              variant="outline"
              type="button"
              onClick={onNavigateDraft}
              ariaLabel="مشاهده و بررسی پیش‌نویس استخراج‌شده توسط هوش مصنوعی"
            >
              مشاهده پیش‌نویس استخراج‌شده
            </WireframeButton>
          </div>
        )}

        {/* 1. Title Field */}
        <WireframeInput
          label="عنوان یادآور"
          name="title"
          value={formData.title}
          onChange={handleChange}
          placeholder="مثال: قرص متفورمین ۵۰۰ (یا نوبت فیزیوتراپی)"
          hint="عنوان دارو، آزمایش، معاینه یا فعالیت مراقبتی"
          error={errors.title}
          required
        />

        {/* 2. Description Field */}
        <WireframeInput
          type="textarea"
          label="دستورالعمل و توضیحات مصرف (اختیاری)"
          name="description"
          value={formData.description || ''}
          onChange={handleChange}
          placeholder="مثال: بعد از ناهار همراه با آب فراوان میل شود. در صورت احساس سرگیجه گزارش شود."
          hint="دستور مصرف پزشک، توصیه‌های غذایی یا نکات مهم"
          rows={3}
        />

        {/* 3 & 4. Date and Time Fields */}
        <div className="wf-grid-2">
          <WireframeInput
            type="text"
            label="تاریخ شروع یادآوری"
            name="date"
            value={formData.date}
            onChange={handleChange}
            placeholder="۱۴۰۲/۱۲/۱۴"
            hint="قالب: سال/ماه/روز"
            error={errors.date}
            required
          />

          <WireframeInput
            type="text"
            label="ساعت یادآوری"
            name="time"
            value={formData.time}
            onChange={handleChange}
            placeholder="۰۸:۳۰"
            hint="قالب ۲۴ ساعته (۰۰:۰۰ تا ۲۳:۵۹)"
            error={errors.time}
            required
          />
        </div>

        {/* 5 & 6. Repetition and Active Status */}
        <div className="wf-grid-2">
          <WireframeInput
            type="select"
            label="تکرار یادآور"
            name="repetition"
            value={formData.repetition}
            onChange={handleChange}
            hint="دوره زمانی تکرار اعلان"
            options={[
              { value: 'بدون تکرار', label: 'بدون تکرار (یک‌باره)' },
              { value: 'روزانه', label: 'روزانه (هر روز یک بار)' },
              { value: 'هر ۱۲ ساعت', label: 'هر ۱۲ ساعت (دو بار در روز)' },
              { value: 'هر ۸ ساعت', label: 'هر ۸ ساعت (سه بار در روز)' },
              { value: 'هفتگی', label: 'هفتگی (یک روز در هفته)' },
              { value: 'ماهانه', label: 'ماهانه' }
            ]}
          />

          <WireframeInput
            type="select"
            label="وضعیت فعال بودن یادآور"
            name="isActive"
            value={String(formData.isActive)}
            onChange={handleChange}
            hint="آیا این یادآور هم‌اکنون فعال باشد؟"
            options={[
              { value: 'true', label: 'فعال [✓] — اعلان‌ها در زمان مقرر ارسال شوند' },
              { value: 'false', label: 'غیرفعال [⊘] — موقتاً متوقف و خاموش باشد' }
            ]}
          />
        </div>

        {/* Category and Alert Type */}
        <div className="wf-grid-2">
          <WireframeInput
            type="select"
            label="دسته‌بندی موضوعی"
            name="category"
            value={formData.category || 'دارو'}
            onChange={handleChange}
            hint="گروه‌بندی جهت سازماندهی آسان‌تر"
            options={[
              { value: 'دارو', label: 'مصرف دارو' },
              { value: 'پایش سلامت', label: 'پایش سلامت (قند، فشار، وزن)' },
              { value: 'معاینه', label: 'نوبت معاینه و ویزیت' },
              { value: 'سایر', label: 'سایر امور مراقبتی' }
            ]}
          />

          <WireframeInput
            type="select"
            label="شیوه هشدار و اعلان"
            name="alertType"
            value={formData.alertType || 'صوتی و اعلان گوشی'}
            onChange={handleChange}
            hint="نحوه مطلع‌سازی بیمار در زمان مقرر"
            options={[
              { value: 'صوتی و اعلان گوشی', label: 'زنگ بلند و اعلان در سامانه' },
              { value: 'پیامک صوتی خودکار', label: 'تماس تلفنی خودکار (مناسب سالمندان)' },
              { value: 'پیامک متنی', label: 'ارسال پیامک متنی (SMS)' }
            ]}
          />
        </div>

        {/* Action Buttons */}
        <div className="wf-actions-bar" style={{ display: 'flex', gap: '12px', marginTop: '24px', flexWrap: 'wrap' }}>
          <WireframeButton
            type="submit"
            variant="primary"
            size="lg"
            disabled={isSubmitting}
            style={{ minHeight: '52px', minWidth: '180px', fontWeight: '800' }}
            ariaLabel={mode === 'create' ? 'ذخیره و ثبت یادآور جدید' : 'ذخیره تغییرات یادآور'}
          >
            {mode === 'create' ? 'ذخیره و ثبت یادآور' : 'ذخیره تغییرات'}
          </WireframeButton>

          <WireframeButton
            type="button"
            variant="outline"
            size="lg"
            style={{ minHeight: '52px', minWidth: '140px' }}
            onClick={onCancel}
            ariaLabel="انصراف از تغییرات و بازگشت"
          >
            انصراف و بازگشت
          </WireframeButton>
        </div>
      </WireframeCard>
    </form>
  );
}
