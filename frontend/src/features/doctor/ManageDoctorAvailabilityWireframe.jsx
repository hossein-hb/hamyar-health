import React, { useState } from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeInput,
  WireframeSection
} from '../../components/common';

/**
 * B1-10: B. Manage Doctor Availability Wireframe
 * Features:
 * - List of days of week with active/inactive toggles
 * - Available time slots per day
 * - Add new time slot capability
 * - Remove time slot capability
 * - Save changes and cancel actions
 */
export default function ManageDoctorAvailabilityWireframe({ onNavigate }) {
  const [selectedDay, setSelectedDay] = useState('دوشنبه');
  const [newSlotStart, setNewSlotStart] = useState('18:00');
  const [newSlotEnd, setNewSlotEnd] = useState('18:30');
  const [newSlotType, setNewSlotType] = useState('هر دو (حضوری یا مجازی)');

  const [schedule, setSchedule] = useState({
    'شنبه': {
      active: true,
      slots: [
        { id: 1, start: '۰۹:۰۰', end: '۰۹:۳۰', type: 'حضوری' },
        { id: 2, start: '۰۹:۳۰', end: '۱۰:۰۰', type: 'حضوری' },
        { id: 3, start: '۱۰:۰۰', end: '۱۰:۳۰', type: 'حضوری' },
        { id: 4, start: '۱۶:۰۰', end: '۱۶:۳۰', type: 'مجازی' }
      ]
    },
    'یکشنبه': {
      active: false,
      slots: []
    },
    'دوشنبه': {
      active: true,
      slots: [
        { id: 5, start: '۱۰:۰۰', end: '۱۰:۳۰', type: 'حضوری' },
        { id: 6, start: '۱۱:۰۰', end: '۱۱:۳۰', type: 'مجازی' },
        { id: 7, start: '۱۲:۳۰', end: '۱۳:۰۰', type: 'حضوری' },
        { id: 8, start: '۱۶:۰۰', end: '۱۶:۳۰', type: 'مجازی' }
      ]
    },
    'سه‌شنبه': {
      active: true,
      slots: [
        { id: 9, start: '۰۹:۰۰', end: '۰۹:۳۰', type: 'حضوری' },
        { id: 10, start: '۱۰:۰۰', end: '۱۰:۳۰', type: 'حضوری' }
      ]
    },
    'چهارشنبه': {
      active: true,
      slots: [
        { id: 11, start: '۱۵:۰۰', end: '۱۵:۳۰', type: 'مجازی' },
        { id: 12, start: '۱۶:۰۰', end: '۱۶:۳۰', type: 'مجازی' }
      ]
    },
    'پنج‌شنبه': {
      active: false,
      slots: []
    },
    'جمعه': {
      active: false,
      slots: []
    }
  });

  const currentDayData = schedule[selectedDay] || { active: false, slots: [] };

  const handleToggleDay = (day) => {
    setSchedule((prev) => ({
      ...prev,
      [day]: {
        ...prev[day],
        active: !prev[day].active
      }
    }));
  };

  const handleRemoveSlot = (slotId) => {
    setSchedule((prev) => ({
      ...prev,
      [selectedDay]: {
        ...prev[selectedDay],
        slots: prev[selectedDay].slots.filter((s) => s.id !== slotId)
      }
    }));
  };

  const handleAddSlot = (e) => {
    e.preventDefault();
    const newSlot = {
      id: Date.now(),
      start: newSlotStart,
      end: newSlotEnd,
      type: newSlotType
    };
    setSchedule((prev) => ({
      ...prev,
      [selectedDay]: {
        ...prev[selectedDay],
        slots: [...prev[selectedDay].slots, newSlot]
      }
    }));
  };

  const handleSaveAll = () => {
    alert('برنامه زمان‌بندی حضور و ویزیت با موفقیت ذخیره شد (شبیه‌سازی).');
    onNavigate('doctor-dashboard');
  };

  return (
    <div className="wf-doctor-availability" aria-label="مدیریت زمان‌های حضور پزشک">
      <WireframePageTitle
        title="مدیریت زمان‌های حضور و ساعات ویزیت"
        subtitle="تعیین روزها و اسلات‌های زمانی مجاز جهت نوبت‌دهی به بیماران حضوری و مجازی"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('doctor-dashboard')}>میز کار پزشک</a> » تنظیم ساعات حضور
          </span>
        }
        action={
          <div style={{ display: 'flex', gap: '8px' }}>
            <WireframeButton variant="primary" onClick={handleSaveAll}>
              ذخیره تغییرات برنامه
            </WireframeButton>
            <WireframeButton variant="outline" onClick={() => onNavigate('doctor-dashboard')}>
              انصراف
            </WireframeButton>
          </div>
        }
      />

      {/* Weekday Selection Bar */}
      <WireframeSection title="انتخاب روز کاری و وضعیت حضور">
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(130px, 1fr))', gap: '10px' }}>
          {Object.keys(schedule).map((day) => {
            const isSelected = selectedDay === day;
            const dayData = schedule[day];
            return (
              <div
                key={day}
                style={{
                  border: isSelected ? '2px solid #18181b' : '1px solid var(--color-border)',
                  backgroundColor: isSelected ? '#f4f4f5' : '#ffffff',
                  padding: '12px 10px',
                  borderRadius: 'var(--border-radius)',
                  textAlign: 'center'
                }}
              >
                <div
                  style={{
                    cursor: 'pointer',
                    fontWeight: isSelected ? '800' : '600',
                    fontSize: 'var(--font-size-base)'
                  }}
                  onClick={() => setSelectedDay(day)}
                >
                  {day}
                </div>

                <div style={{ margin: '8px 0' }}>
                  <button
                    type="button"
                    onClick={() => handleToggleDay(day)}
                    style={{
                      border: '1px solid var(--color-border)',
                      backgroundColor: dayData.active ? '#18181b' : '#f4f4f5',
                      color: dayData.active ? '#ffffff' : '#52525b',
                      fontSize: 'var(--font-size-xs)',
                      padding: '4px 8px',
                      cursor: 'pointer',
                      borderRadius: '2px',
                      width: '100%'
                    }}
                  >
                    {dayData.active ? 'فعال [حضور دارد]' : 'غیرفعال [عدم حضور]'}
                  </button>
                </div>

                <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
                  {dayData.active ? `${dayData.slots.length} بازه زمانی` : 'تعطیل'}
                </div>
              </div>
            );
          })}
        </div>
      </WireframeSection>

      {/* Active Day Configuration */}
      <WireframeCard title={`ساعات ویزیت روز ${selectedDay}`} highlight>
        {!currentDayData.active ? (
          <div className="wf-empty-state">
            <p style={{ fontWeight: 'bold' }}>روز {selectedDay} به عنوان روز غیرکاری تنظیم شده است.</p>
            <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', margin: '8px 0 16px' }}>
              برای تعریف ساعت ویزیت، ابتدا این روز را فعال کنید.
            </p>
            <WireframeButton variant="primary" onClick={() => handleToggleDay(selectedDay)}>
              فعال‌سازی روز {selectedDay}
            </WireframeButton>
          </div>
        ) : (
          <div>
            {/* List of Time Slots */}
            <div style={{ marginBottom: '24px' }}>
              <div style={{ fontWeight: '700', marginBottom: '12px', fontSize: 'var(--font-size-base)' }}>
                اسلات‌های زمانی تعریف‌شده برای {selectedDay}:
              </div>

              {currentDayData.slots.length === 0 ? (
                <div className="wf-empty-state" style={{ padding: '24px' }}>
                  هیچ بازه زمانی برای این روز ثبت نشده است. از فرم زیر ساعت جدید اضافه کنید.
                </div>
              ) : (
                <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(260px, 1fr))', gap: '12px' }}>
                  {currentDayData.slots.map((slot) => (
                    <div
                      key={slot.id}
                      style={{
                        border: '2px solid var(--color-border)',
                        padding: '12px',
                        backgroundColor: '#ffffff',
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: '8px'
                      }}
                    >
                      <div>
                        <div style={{ fontWeight: '800', fontSize: 'var(--font-size-base)' }}>
                          {slot.start} الی {slot.end}
                        </div>
                        <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                          نوع جلسه: <span className="wf-tag">{slot.type}</span>
                        </div>
                      </div>

                      <WireframeButton
                        variant="danger"
                        onClick={() => handleRemoveSlot(slot.id)}
                        ariaLabel={`حذف بازه زمانی ${slot.start} تا ${slot.end}`}
                        style={{ padding: '6px 10px', fontSize: 'var(--font-size-xs)' }}
                      >
                        ✕ حذف
                      </WireframeButton>
                    </div>
                  ))}
                </div>
              )}
            </div>

            {/* Add New Slot Form */}
            <form onSubmit={handleAddSlot} style={{ borderTop: '2px dashed var(--color-border)', paddingTop: '16px' }}>
              <div style={{ fontWeight: '700', marginBottom: '12px', fontSize: 'var(--font-size-base)' }}>
                + افزودن بازه زمانی جدید برای {selectedDay}:
              </div>

              <div className="wf-grid-3">
                <WireframeInput
                  label="ساعت شروع"
                  name="start"
                  value={newSlotStart}
                  onChange={(e) => setNewSlotStart(e.target.value)}
                  placeholder="مثال: ۱۸:۰۰"
                  required
                />

                <WireframeInput
                  label="ساعت پایان"
                  name="end"
                  value={newSlotEnd}
                  onChange={(e) => setNewSlotEnd(e.target.value)}
                  placeholder="مثال: ۱۸:۳۰"
                  required
                />

                <WireframeInput
                  type="select"
                  label="نوع ویزیت مجاز"
                  name="type"
                  value={newSlotType}
                  onChange={(e) => setNewSlotType(e.target.value)}
                  options={[
                    { value: 'هر دو (حضوری یا مجازی)', label: 'هر دو (حضوری یا مجازی)' },
                    { value: 'حضوری', label: 'صرفاً حضوری در مطب' },
                    { value: 'مجازی', label: 'صرفاً مشاوره آنلاین (تصویری/صوتی)' }
                  ]}
                />
              </div>

              <WireframeButton type="submit" variant="secondary" style={{ marginTop: '8px' }}>
                + افزودن این اسلات به روز {selectedDay}
              </WireframeButton>
            </form>
          </div>
        )}

        {/* Global Save Action */}
        <div className="wf-actions-bar" style={{ marginTop: '24px' }}>
          <WireframeButton variant="primary" size="lg" onClick={handleSaveAll}>
            ذخیره تغییرات کلی تقویم
          </WireframeButton>
          <WireframeButton variant="outline" size="lg" onClick={() => onNavigate('doctor-dashboard')}>
            انصراف و بازگشت به داشبورد
          </WireframeButton>
        </div>
      </WireframeCard>
    </div>
  );
}
