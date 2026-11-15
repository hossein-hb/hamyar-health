import React, { useState, useEffect } from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeSection
} from '../../components/common';
import { reminderService } from '../../services/reminderService';
import { Reminder, DailyScheduleItem } from '../../types/reminder';

interface PatientHomePageProps {
  onNavigate: (screenId: string, params?: { reminderId?: string }) => void;
}

export default function PatientHomePage({ onNavigate }: PatientHomePageProps) {
  const [reminders, setReminders] = useState<Reminder[]>([]);
  const [isLoading, setIsLoading] = useState<boolean>(false);
  const [hasError, setHasError] = useState<boolean>(false);
  const [forcedState, setForcedState] = useState<'normal' | 'empty' | 'loading' | 'error'>('normal');

  // Load reminders from service
  const loadReminders = () => {
    setIsLoading(true);
    setHasError(false);
    try {
      const todayReminders = reminderService.getToday();
      setReminders(todayReminders);
      setIsLoading(false);
    } catch {
      setHasError(true);
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadReminders();
    const unsubscribe = reminderService.subscribe(() => {
      loadReminders();
    });
    return () => unsubscribe();
  }, []);

  const handleToggleCompletion = (id: string) => {
    try {
      reminderService.toggleCompletion(id);
    } catch (err) {
      console.error('Error toggling reminder completion:', err);
    }
  };

  // Daily Schedule items (matching Sprint 1 schedule)
  const dailySchedule: DailyScheduleItem[] = [
    {
      id: 'sch-1',
      time: '۰۸:۳۰ صبح',
      title: 'قرص متفورمین ۵۰۰ میلی‌گرم',
      type: 'reminder',
      status: 'مصرف شده [✓]',
      isCompleted: true,
      description: 'همراه با صبحانه کامل'
    },
    {
      id: 'sch-2',
      time: '۱۰:۳۰ صبح',
      title: 'ویزیت حضوری با دکتر سارا فرهادی',
      type: 'appointment',
      status: 'نوبت تأیید شده [✓]',
      isCompleted: false,
      description: 'درمانگاه مرکزی — اتاق ۲۰۴'
    },
    {
      id: 'sch-3',
      time: '۱۳:۱۵ ظهر',
      title: 'قرص لوزارتان ۲۵ (فشار خون)',
      type: 'reminder',
      status: 'در انتظار مصرف [⏳]',
      isCompleted: false,
      description: 'بعد از صرف ناهار'
    },
    {
      id: 'sch-4',
      time: '۱۷:۰۰ عصر',
      title: 'اندازه‌گیری و ثبت قند خون',
      type: 'reminder',
      status: 'در انتظار انجام [⏳]',
      isCompleted: false,
      description: 'پیش از صرف عصرانه'
    },
    {
      id: 'sch-5',
      time: '۲۱:۰۰ شب',
      title: 'قطره چشمی اشک مصنوعی',
      type: 'reminder',
      status: 'زمان‌بندی شده [⏳]',
      isCompleted: false,
      description: 'دو قطره در چشم راست'
    }
  ];

  // Derived state depending on forcedState toggle for testing/evaluation
  const displayedReminders = forcedState === 'empty' ? [] : reminders;
  const showLoading = forcedState === 'loading' || isLoading;
  const showError = forcedState === 'error' || hasError;

  const completedCount = displayedReminders.filter((r) => r.isCompleted).length;
  const pendingCount = displayedReminders.length - completedCount;

  return (
    <div className="wf-patient-dashboard" aria-label="صفحه اصلی بیمار همیار">
      {/* A. Header & Page Title */}
      <WireframePageTitle
        title="صفحه اصلی بیمار (همیار)"
        subtitle="سامانه همیار — نمای کلی وضعیت سلامت، یادآورهای دارویی روزانه و دسترسی سریع"
        action={
          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }} role="group" aria-label="تغییر وضعیت‌های صفحه جهت ارزیابی">
            <WireframeButton
              variant={forcedState === 'normal' ? 'primary' : 'outline'}
              onClick={() => setForcedState('normal')}
              ariaLabel="نمایش یادآورهای واقعی امروز"
            >
              حالت عادی
            </WireframeButton>
            <WireframeButton
              variant={forcedState === 'empty' ? 'primary' : 'outline'}
              onClick={() => setForcedState('empty')}
              ariaLabel="شبیه‌سازی حالت بدون یادآور"
            >
              حالت خالی
            </WireframeButton>
            <WireframeButton
              variant={forcedState === 'loading' ? 'primary' : 'outline'}
              onClick={() => setForcedState('loading')}
              ariaLabel="شبیه‌سازی وضعیت در حال بارگذاری"
            >
              حالت بارگذاری
            </WireframeButton>
            <WireframeButton
              variant={forcedState === 'error' ? 'primary' : 'outline'}
              onClick={() => setForcedState('error')}
              ariaLabel="شبیه‌سازی وضعیت خطا در سامانه"
            >
              حالت خطا
            </WireframeButton>
          </div>
        }
      />

      {/* User Welcome & Profile Section */}
      <section aria-labelledby="patient-welcome-heading">
        <WireframeCard className="highlight" style={{ marginBottom: 'var(--spacing-lg)' }}>
          <div className="wf-flex-between" style={{ flexWrap: 'wrap', gap: '16px' }}>
            <div>
              <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)', fontWeight: 'bold' }}>
                امروز: دوشنبه، ۱۴ اسفند ۱۴۰۲ | سامانه همیار
              </div>
              <h2 id="patient-welcome-heading" style={{ fontSize: 'var(--font-size-xl)', fontWeight: '800', marginTop: '6px' }}>
                سلام، احمد رضایی عزیز
              </h2>
              <p style={{ fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)', marginTop: '6px', lineHeight: '1.6' }}>
                {displayedReminders.length > 0
                  ? `شما امروز ${displayedReminders.length} یادآور سلامت دارید (${completedCount} مورد انجام شده [✓] و ${pendingCount} مورد در انتظار مصرف [⏳]).`
                  : 'امروز هیچ برنامه یا داروی معوقه‌ای ندارید. روز خوبی داشته باشید!'}
              </p>
            </div>

            <div style={{ display: 'flex', gap: '10px', alignItems: 'center', flexWrap: 'wrap' }}>
              <span className="wf-tag" style={{ border: '2px solid #18181b', padding: '6px 12px' }}>
                وضعیت: فعال
              </span>
              <span className="wf-tag" style={{ border: '2px solid var(--color-border)', padding: '6px 12px' }}>
                مخاطب اضطراری: متصل (فرزند)
              </span>
              <WireframeButton
                variant="outline"
                onClick={() => onNavigate('settings')}
                ariaLabel="رفتن به تنظیمات حساب کاربری"
              >
                تنظیمات کاربری
              </WireframeButton>
            </div>
          </div>
        </WireframeCard>
      </section>

      {/* C. Main Actions */}
      <WireframeSection
        title="اقدامات اصلی سامانه"
        description="دسترسی سریع و آسان با کلیدهای بزرگ و خوانا مخصوص بیماران و سالمندان"
      >
        <div className="wf-grid-3">
          {/* Most prominent primary action: «یادآور جدید» */}
          <WireframeCard
            style={{
              textAlign: 'center',
              backgroundColor: '#ffffff',
              border: '3px solid #18181b',
              boxShadow: '0 2px 8px rgba(0,0,0,0.06)'
            }}
          >
            <div style={{ fontSize: '2.5rem', marginBottom: '8px' }} aria-hidden="true">
              [⏰+]
            </div>
            <h3 style={{ fontSize: 'var(--font-size-xl)', fontWeight: '800', marginBottom: '8px' }}>
              یادآور جدید
            </h3>
            <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginBottom: '16px' }}>
              افزودن سریع نوبت مصرف دارو، پایش علائم یا نوبت پزشکی
            </p>
            <WireframeButton
              variant="primary"
              size="lg"
              fullWidth
              style={{ minHeight: '52px', fontSize: '1.125rem', fontWeight: '800' }}
              onClick={() => onNavigate('reminder-create')}
              ariaLabel="ثبت یادآور جدید در سامانه همیار"
            >
              + ثبت یادآور جدید
            </WireframeButton>
          </WireframeCard>

          {/* Action 2: «برنامه من» */}
          <WireframeCard style={{ textAlign: 'center', backgroundColor: '#ffffff' }}>
            <div style={{ fontSize: '2.2rem', marginBottom: '8px' }} aria-hidden="true">
              [📅]
            </div>
            <h3 style={{ fontSize: 'var(--font-size-lg)', fontWeight: '700', marginBottom: '8px' }}>
              برنامه من
            </h3>
            <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginBottom: '16px' }}>
              تقویم زمان‌بندی هفتگی داروها، فعالیت‌ها و نوبت‌های درمان
            </p>
            <WireframeButton
              variant="secondary"
              size="lg"
              fullWidth
              style={{ minHeight: '48px' }}
              onClick={() => onNavigate('my-schedule')}
              ariaLabel="مشاهده صفحه تقویم و برنامه سلامت من"
            >
              مشاهده برنامه من
            </WireframeButton>
          </WireframeCard>

          {/* Action 3: «تنظیمات» */}
          <WireframeCard style={{ textAlign: 'center', backgroundColor: '#ffffff' }}>
            <div style={{ fontSize: '2.2rem', marginBottom: '8px' }} aria-hidden="true">
              [⚙]
            </div>
            <h3 style={{ fontSize: 'var(--font-size-lg)', fontWeight: '700', marginBottom: '8px' }}>
              تنظیمات
            </h3>
            <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginBottom: '16px' }}>
              اندازه قلم، شیوه اعلان صوتی/پیامکی و مخاطبان اضطراری
            </p>
            <WireframeButton
              variant="outline"
              size="lg"
              fullWidth
              style={{ minHeight: '48px' }}
              onClick={() => onNavigate('settings')}
              ariaLabel="رفتن به صفحه تنظیمات شخصی و دسترسی‌پذیری"
            >
              تنظیمات سامانه
            </WireframeButton>
          </WireframeCard>
        </div>
      </WireframeSection>

      {/* B. Today's Reminders («یادآورهای امروز») */}
      <WireframeSection
        title="یادآورهای امروز"
        description="لیست داروها و کارهای مراقبتی زمان‌بندی شده برای تاریخ امروز"
        action={
          <div style={{ display: 'flex', gap: '8px' }}>
            <WireframeButton
              variant="outline"
              onClick={() => onNavigate('reminders-list')}
              ariaLabel="مشاهده تمام یادآورها در صفحه اختصاصی"
            >
              لیست کامل یادآورها
            </WireframeButton>
            <WireframeButton
              variant="primary"
              onClick={() => onNavigate('reminder-create')}
              ariaLabel="افزودن یادآور جدید"
            >
              + یادآور جدید
            </WireframeButton>
          </div>
        }
      >
        {/* State 1: Loading State */}
        {showLoading && (
          <div
            className="wf-empty-state"
            role="status"
            aria-live="polite"
            aria-busy="true"
            style={{ padding: '36px 20px', textAlign: 'center' }}
          >
            <div className="wf-empty-icon" aria-hidden="true">[⏳]</div>
            <h3 style={{ fontSize: 'var(--font-size-lg)', fontWeight: '700', marginBottom: '8px' }}>
              در حال بارگذاری یادآورهای امروز...
            </h3>
            <p style={{ fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)' }}>
              لطفاً چند لحظه شکیبا باشید.
            </p>
          </div>
        )}

        {/* State 2: Error State */}
        {!showLoading && showError && (
          <div
            className="wf-empty-state"
            role="alert"
            style={{
              padding: '36px 20px',
              border: '2px solid #18181b',
              backgroundColor: '#fafafb',
              textAlign: 'center'
            }}
          >
            <div className="wf-empty-icon" aria-hidden="true">[✕]</div>
            <h3 style={{ fontSize: 'var(--font-size-lg)', fontWeight: '800', marginBottom: '8px' }}>
              خطا در دریافت یادآورهای امروز
            </h3>
            <p style={{ fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)', marginBottom: '20px' }}>
              ارتباط با سامانه برقرار نشد. اطلاعات در دسترس نیست.
            </p>
            <WireframeButton
              variant="primary"
              size="lg"
              onClick={() => {
                setForcedState('normal');
                loadReminders();
              }}
              ariaLabel="تلاش مجدد برای دریافت یادآورها"
            >
              تلاش مجدد
            </WireframeButton>
          </div>
        )}

        {/* State 3: Empty State (No Reminders) */}
        {!showLoading && !showError && displayedReminders.length === 0 && (
          <div
            className="wf-empty-state"
            role="status"
            aria-label="وضعیت بدون یادآور برای امروز"
            style={{ padding: '40px 20px', textAlign: 'center' }}
          >
            <div className="wf-empty-icon" aria-hidden="true">[∅]</div>
            <h3 style={{ fontSize: 'var(--font-size-lg)', fontWeight: '800', marginBottom: '8px' }}>
              هیچ یادآوری برای امروز ثبت نشده است
            </h3>
            <p style={{ fontSize: 'var(--font-size-base)', color: 'var(--color-text-muted)', maxWidth: '480px', margin: '0 auto 20px' }}>
              شما در حال حاضر هیچ داروی زمان‌بندی شده یا نوبت مراقبتی برای امروز ندارید. می‌توانید با دکمه زیر یادآور جدیدی ثبت کنید.
            </p>
            <WireframeButton
              variant="primary"
              size="lg"
              style={{ minHeight: '50px' }}
              onClick={() => onNavigate('reminder-create')}
              ariaLabel="ثبت اولین یادآور امروز در سامانه"
            >
              + ثبت اولین یادآور امروز
            </WireframeButton>
          </div>
        )}

        {/* State 4: Populated Reminders List */}
        {!showLoading && !showError && displayedReminders.length > 0 && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }} role="list" aria-label="فهرست یادآورهای امروز">
            {displayedReminders.map((reminder) => {
              const isCompleted = !!reminder.isCompleted;
              const statusText = isCompleted ? 'مصرف شده [✓]' : 'در انتظار مصرف [⏳]';

              return (
                <div
                  key={reminder.id}
                  role="listitem"
                  style={{
                    border: isCompleted ? '2px solid var(--color-border)' : '2px solid var(--color-border-dark)',
                    backgroundColor: isCompleted ? '#f3f4f6' : '#ffffff',
                    padding: '16px 20px',
                    borderRadius: 'var(--border-radius)',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    flexWrap: 'wrap',
                    gap: '14px'
                  }}
                >
                  {/* Time box and details */}
                  <div style={{ display: 'flex', alignItems: 'center', gap: '16px', flexWrap: 'wrap' }}>
                    <div
                      style={{
                        border: '2px solid var(--color-border-dark)',
                        padding: '10px 16px',
                        textAlign: 'center',
                        minWidth: '100px',
                        backgroundColor: isCompleted ? '#e5e7eb' : '#f9fafb'
                      }}
                    >
                      <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)', fontWeight: 'bold' }}>
                        ساعت
                      </div>
                      <div style={{ fontWeight: '800', fontSize: 'var(--font-size-base)', direction: 'ltr' }}>
                        {reminder.time}
                      </div>
                    </div>

                    <div>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                        <h4 style={{ fontWeight: '800', fontSize: 'var(--font-size-lg)', margin: 0 }}>
                          {reminder.title}
                        </h4>
                        <span className="wf-tag" style={{ fontWeight: 'bold' }}>
                          {reminder.category || 'دارو'}
                        </span>
                        <span className="wf-tag" style={{ fontSize: '0.75rem' }}>
                          تکرار: {reminder.repetition}
                        </span>
                      </div>

                      {reminder.description && (
                        <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '4px', marginBottom: 0 }}>
                          {reminder.description}
                        </p>
                      )}

                      <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-light)', marginTop: '4px' }}>
                        تاریخ ثبت: {reminder.date} {reminder.alertType ? `| شیوه اعلان: ${reminder.alertType}` : ''}
                      </div>
                    </div>
                  </div>

                  {/* Status indicator (Text + Icon, not color alone!) and actions */}
                  <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
                    <div
                      style={{
                        border: isCompleted ? '2px solid #71717a' : '2px solid #18181b',
                        padding: '8px 14px',
                        fontSize: 'var(--font-size-sm)',
                        fontWeight: '800',
                        backgroundColor: isCompleted ? '#e4e4e7' : '#ffffff',
                        display: 'flex',
                        alignItems: 'center',
                        gap: '6px'
                      }}
                      role="status"
                    >
                      <span>وضعیت:</span>
                      <span>{statusText}</span>
                    </div>

                    {/* Action: Toggle completion */}
                    <WireframeButton
                      variant={isCompleted ? 'outline' : 'primary'}
                      style={{ minHeight: '44px' }}
                      onClick={() => handleToggleCompletion(reminder.id)}
                      ariaLabel={isCompleted ? `علامت‌گذاری ${reminder.title} به عنوان انجام نشده` : `ثبت مصرف دارو برای ${reminder.title}`}
                    >
                      {isCompleted ? 'تغییر به مصرف نشده' : 'ثبت مصرف [✓]'}
                    </WireframeButton>

                    {/* Action: View or Edit */}
                    <WireframeButton
                      variant="outline"
                      style={{ minHeight: '44px' }}
                      onClick={() => onNavigate('reminder-edit', { reminderId: reminder.id })}
                      ariaLabel={`مشاهده و ویرایش یادآور ${reminder.title}`}
                    >
                      ویرایش / مشاهده
                    </WireframeButton>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </WireframeSection>

      {/* D. Daily Schedule («برنامه زمانی امروز») */}
      <WireframeSection
        title="برنامه زمانی روزانه (امروز)"
        description="ترتیب زمانی داروها، آزمایش‌ها و ویزیت‌های پزشکی امروز بدون شلوغی بصری"
      >
        <WireframeCard style={{ backgroundColor: '#ffffff', padding: '16px 20px' }}>
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }} role="list" aria-label="گاه‌شمار فعالیت‌های امروز">
            {dailySchedule.map((item, idx) => (
              <div
                key={item.id}
                role="listitem"
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  padding: '12px 16px',
                  borderRight: idx === 1 ? '4px solid #18181b' : '4px solid #71717a',
                  borderBottom: idx < dailySchedule.length - 1 ? '1px solid var(--color-border-light)' : 'none',
                  backgroundColor: item.isCompleted ? '#f9fafb' : '#ffffff',
                  flexWrap: 'wrap',
                  gap: '8px'
                }}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: '14px' }}>
                  <div style={{ fontWeight: '800', minWidth: '85px', fontSize: 'var(--font-size-base)', direction: 'ltr', textAlign: 'right' }}>
                    {item.time}
                  </div>
                  <div>
                    <div style={{ fontWeight: '700', fontSize: 'var(--font-size-base)' }}>
                      {item.title}
                    </div>
                    {item.description && (
                      <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
                        {item.description}
                      </div>
                    )}
                  </div>
                </div>

                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <span
                    className="wf-tag"
                    style={{
                      fontWeight: 'bold',
                      border: '1px solid var(--color-border)',
                      backgroundColor: item.isCompleted ? '#e4e4e7' : '#ffffff'
                    }}
                  >
                    {item.status}
                  </span>
                  {item.type === 'appointment' && (
                    <WireframeButton
                      variant="outline"
                      size="normal"
                      style={{ minHeight: '40px', padding: '6px 12px' }}
                      onClick={() => onNavigate('appointment-summary')}
                      ariaLabel="مشاهده مشخصات نوبت پزشک"
                    >
                      جزئیات نوبت
                    </WireframeButton>
                  )}
                </div>
              </div>
            ))}
          </div>

          <div style={{ marginTop: '16px', textAlign: 'center', borderTop: '1px solid var(--color-border-light)', paddingTop: '12px' }}>
            <WireframeButton
              variant="secondary"
              onClick={() => onNavigate('my-schedule')}
              ariaLabel="مشاهده تقویم کامل هفتگی در صفحه برنامه من"
            >
              مشاهده تقویم کامل هفتگی در «برنامه من» »
            </WireframeButton>
          </div>
        </WireframeCard>
      </WireframeSection>

      {/* Upcoming Appointment & Assessment Cards (Sprint 1 Integration) */}
      <div className="wf-grid-2">
        <WireframeCard title="نوبت ویزیت بعدی شما" tag="ویزیت تأیید شده">
          <div style={{ display: 'flex', gap: '16px', alignItems: 'center', marginBottom: '16px', flexWrap: 'wrap' }}>
            <div className="wf-avatar-box" style={{ width: '56px', height: '56px', fontSize: '1rem' }} aria-hidden="true">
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
          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
            <WireframeButton
              variant="secondary"
              onClick={() => onNavigate('appointment-summary')}
              ariaLabel="مشاهده جزئیات نوبت دکتر سارا فرهادی"
            >
              مشاهده جزئیات نوبت
            </WireframeButton>
            <WireframeButton
              variant="outline"
              onClick={() => onNavigate('doctors-list')}
              ariaLabel="تغییر یا رزرو نوبت جدید"
            >
              رزرو نوبت جدید
            </WireframeButton>
          </div>
        </WireframeCard>

        <WireframeCard title="ارزیابی هوشمند علائم" tag="راهنمای اولیه">
          <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginBottom: '16px' }}>
            در صورت بروز علائم جدید مانند سردرد، سرگیجه یا تغییرات فشار خون، ارزیابی اولیه را تکمیل کرده و تخصص پیشنهادی را مشاهده نمایید.
          </p>
          <div className="wf-disclaimer-box" style={{ padding: '8px 12px', fontSize: 'var(--font-size-xs)', marginBottom: '12px' }}>
            صرفاً راهنمای اطلاع‌رسانی است و تشخیص پزشکی تلقی نمی‌شود.
          </div>
          <WireframeButton
            variant="outline"
            fullWidth
            onClick={() => onNavigate('initial-assessment')}
            ariaLabel="شروع ارزیابی هوشمند علائم"
          >
            شروع ارزیابی علائم
          </WireframeButton>
        </WireframeCard>
      </div>
    </div>
  );
}
