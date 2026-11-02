import React, { useState } from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeInput,
  WireframeSection
} from '../../components/common';

/**
 * B1-10: D. Appointment Booking Wireframe
 * Features:
 * - Selected doctor information summary
 * - Session type selection: «حضوری» vs «مجازی»
 * - Available dates selection
 * - Available time slots selection
 * - Continue action (leads to summary)
 */
export default function AppointmentBookingWireframe({
  onNavigate,
  selectedDoctor,
  onBookingDetails
}) {
  const doctor = selectedDoctor || {
    id: 'doc-1',
    name: 'دکتر سارا فرهادی',
    specialty: 'متخصص بیماری‌های قلب و عروق',
    hospital: 'مرکز قلب تهران — کلینیک همیار',
    medicalCode: '۸۴۹۲۳'
  };

  const [sessionType, setSessionType] = useState('حضوری'); // 'حضوری' | 'مجازی'
  const [selectedDate, setSelectedDate] = useState('چهارشنبه ۱۶ اسفند');
  const [selectedSlot, setSelectedSlot] = useState('۱۰:۳۰ صبح');
  const [patientNotes, setPatientNotes] = useState('');

  const availableDates = [
    { label: 'چهارشنبه ۱۶ اسفند', slotsCount: 4 },
    { label: 'پنج‌شنبه ۱۷ اسفند', slotsCount: 2 },
    { label: 'شنبه ۱۹ اسفند', slotsCount: 5 },
    { label: 'دوشنبه ۲۱ اسفند', slotsCount: 3 }
  ];

  const availableSlots = [
    { time: '۰۹:۳۰ صبح', type: 'هر دو' },
    { time: '۱۰:۰۰ صبح', type: 'هر دو' },
    { time: '۱۰:۳۰ صبح', type: 'هر دو' },
    { time: '۱۱:۳۰ ظهر', type: 'مجازی' },
    { time: '۱۶:۰۰ عصر', type: 'حضوری' },
    { time: '۱۶:۳۰ عصر', type: 'هر دو' }
  ];

  const handleContinue = (e) => {
    e.preventDefault();
    if (onBookingDetails) {
      onBookingDetails({
        doctor,
        sessionType,
        date: selectedDate,
        time: selectedSlot,
        notes: patientNotes
      });
    }
    onNavigate('appointment-summary');
  };

  return (
    <div className="wf-appointment-booking" aria-label="رزرو نوبت پزشک">
      <WireframePageTitle
        title="انتخاب زمان و نوع ویزیت"
        subtitle="تعیین تاریخ، ساعت و شیوه حضور در جلسه معاینه"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>داشبورد</a> » <a onClick={() => onNavigate('doctors-list')}>انتخاب پزشک</a> » رزرو نوبت
          </span>
        }
        action={
          <WireframeButton variant="outline" onClick={() => onNavigate('doctors-list')}>
            تغییر پزشک
          </WireframeButton>
        }
      />

      {/* Selected Doctor Info Banner */}
      <WireframeCard title="پزشک معالج انتخابی" highlight tag="پزشک طرف قرارداد">
        <div style={{ display: 'flex', gap: '16px', alignItems: 'center' }}>
          <div className="wf-avatar-box" style={{ width: '56px', height: '56px' }}>
            پزشک
          </div>
          <div>
            <div style={{ fontWeight: '800', fontSize: 'var(--font-size-lg)' }}>
              {doctor.name}
            </div>
            <div style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '2px' }}>
              {doctor.specialty} | شماره نظام: {doctor.medicalCode}
            </div>
            <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)' }}>
              محل ویزیت: {doctor.hospital}
            </div>
          </div>
        </div>
      </WireframeCard>

      <form onSubmit={handleContinue}>
        {/* Step 1: Session Type Selection */}
        <WireframeSection
          title="۱. شیوه برگزاری جلسه ویزیت"
          description="لطفاً نوع مشاوره پزشکی خود را مشخص فرمایید"
        >
          <div className="wf-grid-2">
            <button
              type="button"
              onClick={() => setSessionType('حضوری')}
              style={{
                border: sessionType === 'حضوری' ? '3px solid #18181b' : '2px solid var(--color-border)',
                backgroundColor: sessionType === 'حضوری' ? '#f4f4f5' : '#ffffff',
                padding: '20px',
                textAlign: 'right',
                borderRadius: 'var(--border-radius)',
                cursor: 'pointer'
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ fontSize: 'var(--font-size-lg)', fontWeight: '800' }}>
                  ویزیت حضوری
                </span>
                <span className="wf-tag">{sessionType === 'حضوری' ? 'انتخاب شده ✓' : 'انتخاب'}</span>
              </div>
              <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '8px' }}>
                مراجعه به مطب یا درمانگاه مرکزی جهت معاینه فیزیکی، سنجش علائم و ارزیابی بالینی.
              </p>
            </button>

            <button
              type="button"
              onClick={() => setSessionType('مجازی')}
              style={{
                border: sessionType === 'مجازی' ? '3px solid #18181b' : '2px solid var(--color-border)',
                backgroundColor: sessionType === 'مجازی' ? '#f4f4f5' : '#ffffff',
                padding: '20px',
                textAlign: 'right',
                borderRadius: 'var(--border-radius)',
                cursor: 'pointer'
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ fontSize: 'var(--font-size-lg)', fontWeight: '800' }}>
                  ویزیت مجازی (آنلاین)
                </span>
                <span className="wf-tag">{sessionType === 'مجازی' ? 'انتخاب شده ✓' : 'انتخاب'}</span>
              </div>
              <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '8px' }}>
                جلسه ویدیویی و صوتی مستقیم در بستر وب‌سایت، بدون نیاز به خروج از منزل (مناسب سالمندان).
              </p>
            </button>
          </div>
        </WireframeSection>

        {/* Step 2: Available Dates */}
        <WireframeSection
          title="۲. تاریخ‌های در دسترس پزشک"
          description="یکی از روزهای فعال تقویم کاری پزشک را انتخاب کنید"
        >
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))', gap: '10px' }}>
            {availableDates.map((d) => {
              const isSelected = selectedDate === d.label;
              return (
                <button
                  key={d.label}
                  type="button"
                  onClick={() => setSelectedDate(d.label)}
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
                  <div style={{ fontSize: 'var(--font-size-base)', fontWeight: 'bold' }}>{d.label}</div>
                  <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                    {d.slotsCount} نوبت آزاد
                  </div>
                </button>
              );
            })}
          </div>
        </WireframeSection>

        {/* Step 3: Available Time Slots */}
        <WireframeSection
          title={`۳. ساعت‌های مجاز در تاریخ: ${selectedDate}`}
          description="یکی از اسلات‌های زمانی زیر را انتخاب فرمایید"
        >
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(140px, 1fr))', gap: '10px' }}>
            {availableSlots.map((slot) => {
              const isSelected = selectedSlot === slot.time;
              return (
                <button
                  key={slot.time}
                  type="button"
                  onClick={() => setSelectedSlot(slot.time)}
                  style={{
                    border: isSelected ? '2px solid #18181b' : '1px solid var(--color-border)',
                    backgroundColor: isSelected ? '#18181b' : '#ffffff',
                    color: isSelected ? '#ffffff' : '#18181b',
                    padding: '12px 8px',
                    textAlign: 'center',
                    cursor: 'pointer',
                    borderRadius: 'var(--border-radius)',
                    fontWeight: 'bold',
                    fontSize: 'var(--font-size-base)'
                  }}
                >
                  <div>{slot.time}</div>
                  <div style={{ fontSize: '0.75rem', opacity: 0.8, marginTop: '2px' }}>
                    {slot.type}
                  </div>
                </button>
              );
            })}
          </div>
        </WireframeSection>

        {/* Step 4: Patient Notes / Reason */}
        <WireframeSection title="۴. دلیل مراجعه و یادداشت اختیاری برای پزشک">
          <WireframeInput
            type="textarea"
            label="علت مراجعه یا سابقه علائم اخیر"
            name="notes"
            value={patientNotes}
            onChange={(e) => setPatientNotes(e.target.value)}
            placeholder="مثال: کنترل فشار خون ماهیانه و بررسی نتایج آزمایش قند ناشتا"
            hint="پزشک پیش از شروع جلسه این توضیحات را مطالعه خواهد کرد"
            rows={2}
          />
        </WireframeSection>

        {/* Navigation Action Bar */}
        <div className="wf-actions-bar">
          <WireframeButton type="submit" variant="primary" size="lg">
            ادامه و مشاهده خلاصه نوبت »
          </WireframeButton>
          <WireframeButton
            variant="outline"
            size="lg"
            onClick={() => onNavigate('doctors-list')}
          >
            انصراف و بازگشت به لیست پزشکان
          </WireframeButton>
        </div>
      </form>
    </div>
  );
}
