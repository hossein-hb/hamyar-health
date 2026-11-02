import React, { useState } from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeSection
} from '../../components/common';

/**
 * Patient Schedule («برنامه من») Wireframe
 * Displays weekly schedule, reminder agenda, and appointment calendar
 */
export default function MyScheduleWireframe({ onNavigate }) {
  const [selectedDay, setSelectedDay] = useState('دوشنبه');

  const days = [
    { name: 'شنبه', date: '۱۲ اسفند', count: 3 },
    { name: 'یکشنبه', date: '۱۳ اسفند', count: 2 },
    { name: 'دوشنبه', date: '۱۴ اسفند (امروز)', count: 4, isToday: true },
    { name: 'سه‌شنبه', date: '۱۵ اسفند', count: 3 },
    { name: 'چهارشنبه', date: '۱۶ اسفند', count: 2, hasDoctor: true },
    { name: 'پنج‌شنبه', date: '۱۷ اسفند', count: 1 },
    { name: 'جمعه', date: '۱۸ اسفند', count: 1 }
  ];

  return (
    <div className="wf-my-schedule" aria-label="برنامه هفتگی بیمار">
      <WireframePageTitle
        title="برنامه من (تقویم سلامت)"
        subtitle="برنامه هفتگی داروها، آزمایش‌ها و ویزیت‌های پزشکی زمان‌بندی شده"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>خانه</a> » برنامه من
          </span>
        }
        action={
          <div style={{ display: 'flex', gap: '8px' }}>
            <WireframeButton variant="primary" onClick={() => onNavigate('reminder-create')}>
              + افزودن یادآور
            </WireframeButton>
            <WireframeButton variant="outline" onClick={() => onNavigate('patient-dashboard')}>
              بازگشت به داشبورد
            </WireframeButton>
          </div>
        }
      />

      {/* Week Day Selector */}
      <WireframeSection title="انتخاب روز هفته">
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(130px, 1fr))', gap: '8px' }}>
          {days.map((day) => {
            const isSelected = selectedDay.startsWith(day.name);
            return (
              <button
                key={day.name}
                type="button"
                onClick={() => setSelectedDay(day.name)}
                style={{
                  border: isSelected ? '2px solid #18181b' : '1px solid var(--color-border)',
                  backgroundColor: isSelected ? '#e4e4e7' : '#ffffff',
                  padding: '12px 8px',
                  textAlign: 'center',
                  cursor: 'pointer',
                  borderRadius: 'var(--border-radius)',
                  fontWeight: isSelected ? '800' : 'normal'
                }}
              >
                <div style={{ fontSize: 'var(--font-size-base)', fontWeight: 'bold' }}>{day.name}</div>
                <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                  {day.date}
                </div>
                <div style={{ marginTop: '6px' }}>
                  <span className="wf-tag" style={{ fontSize: '0.75rem' }}>
                    {day.count} برنامه
                  </span>
                </div>
                {day.hasDoctor && (
                  <div style={{ fontSize: '0.75rem', fontWeight: 'bold', marginTop: '4px' }}>
                    [ویزیت پزشک]
                  </div>
                )}
              </button>
            );
          })}
        </div>
      </WireframeSection>

      {/* Daily Agenda for the selected day */}
      <WireframeSection title={`برنامه‌های روز: ${selectedDay}`}>
        <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
          <WireframeCard title="۰۸:۳۰ صبح — قرص متفورمین ۵۰۰ (دارو)" tag="تکرار روزانه">
            <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
              همراه با صبحانه مصرف شود. یادآور فعال با هشدار تلفنی در صورت عدم تأیید تا ۳۰ دقیقه.
            </p>
            <div style={{ marginTop: '12px', display: 'flex', gap: '8px' }}>
              <WireframeButton variant="outline" onClick={() => onNavigate('reminder-edit')}>
                ویرایش یادآور
              </WireframeButton>
            </div>
          </WireframeCard>

          <WireframeCard title="۱۳:۱۵ ظهر — قرص لوزارتان ۲۵ (دارو)" tag="تکرار روزانه">
            <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
              کنترل فشار خون بعد از ناهار.
            </p>
            <div style={{ marginTop: '12px', display: 'flex', gap: '8px' }}>
              <WireframeButton variant="outline" onClick={() => onNavigate('reminder-edit')}>
                ویرایش یادآور
              </WireframeButton>
            </div>
          </WireframeCard>

          <WireframeCard title="۱۷:۰۰ عصر — پیاده‌روی و اندازه‌گیری فشار (فعالیت مراقبتی)" tag="پایش">
            <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)' }}>
              مدت زمان: ۲۰ دقیقه پیاده‌روی آرام در هوای آزاد یا داخل منزل.
            </p>
            <div style={{ marginTop: '12px', display: 'flex', gap: '8px' }}>
              <WireframeButton variant="outline" onClick={() => onNavigate('reminder-edit')}>
                ویرایش یادآور
              </WireframeButton>
            </div>
          </WireframeCard>
        </div>
      </WireframeSection>
    </div>
  );
}
