import React, { useState } from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeInput,
  WireframeSection
} from '../../components/common';

/**
 * B1-10: C. Doctor Selection Wireframe
 * Features:
 * - List of available doctors with specialty and credentials
 * - Clear sample content indicator
 * - Specialty filtering
 * - Action to view available appointment times
 */
export default function DoctorSelectionWireframe({ onNavigate, onSelectDoctor }) {
  const [selectedSpecialty, setSelectedSpecialty] = useState('همه تخصص‌ها');

  const sampleDoctors = [
    {
      id: 'doc-1',
      name: 'دکتر سارا فرهادی',
      specialty: 'متخصص بیماری‌های قلب و عروق',
      medicalCode: 'نظام پزشکی: ۸۴۹۲۳',
      experience: '۱۴ سال سابقه طبابت بالینی',
      hospital: 'مرکز قلب تهران و کلینیک همیار',
      visitTypes: 'حضوری و مجازی',
      nextAvailable: 'چهارشنبه ۱۶ اسفند — ساعت ۱۰:۳۰'
    },
    {
      id: 'doc-2',
      name: 'دکتر محمدرضا صادقی',
      specialty: 'فوق تخصص غدد و متابولیسم (دیابت)',
      medicalCode: 'نظام پزشکی: ۷۲۵۱۱',
      experience: '۱۸ سال سابقه تخصصی',
      hospital: 'بیمارستان شریعتی',
      visitTypes: 'حضوری و مجازی',
      nextAvailable: 'شنبه ۱۹ اسفند — ساعت ۱۱:۰۰'
    },
    {
      id: 'doc-3',
      name: 'دکتر مریم کمالی',
      specialty: 'متخصص بیماری‌های مغز و اعصاب (نورولوژی)',
      medicalCode: 'نظام پزشکی: ۹۱۴۰۲',
      experience: '۱۰ سال سابقه بالینی',
      hospital: 'کلینیک تخصصی توانبخشی',
      visitTypes: 'صرفاً ویزیت مجازی',
      nextAvailable: 'دوشنبه ۲۱ اسفند — ساعت ۱۶:۰۰'
    },
    {
      id: 'doc-4',
      name: 'دکتر علی نوری',
      specialty: 'پزشک عمومی و طب سالمندان',
      medicalCode: 'نظام پزشکی: ۵۶۳۲۹',
      experience: '۲۰ سال سابقه طبابت عمومی',
      hospital: 'درمانگاه جامع سلامت',
      visitTypes: 'حضوری',
      nextAvailable: 'فردا سه‌شنبه ۱۵ اسفند — ساعت ۰۹:۰۰'
    }
  ];

  const filteredDoctors = selectedSpecialty === 'همه تخصص‌ها'
    ? sampleDoctors
    : sampleDoctors.filter((d) => d.specialty.includes(selectedSpecialty));

  const handleSelectDoctor = (doctor) => {
    if (onSelectDoctor) onSelectDoctor(doctor);
    onNavigate('appointment-booking');
  };

  return (
    <div className="wf-doctor-selection" aria-label="انتخاب پزشک">
      <WireframePageTitle
        title="انتخاب پزشک و نوبت‌دهی"
        subtitle="مشاهده پزشکان متخصص همیار سلامت و رزرو زمان ویزیت"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>داشبورد</a> » انتخاب پزشک
          </span>
        }
        action={
          <WireframeButton variant="outline" onClick={() => onNavigate('patient-dashboard')}>
            بازگشت به خانه
          </WireframeButton>
        }
      />

      {/* Mandatory sample content disclaimer */}
      <div className="wf-disclaimer-box" role="note">
        <strong>توجه:</strong> تمامی اسامی پزشکان، تخصص‌ها و ساعات درج‌شده در این صفحه صرفاً محتوای نمونه (Placeholder Data) جهت آزمون وایرفریم بوده و جنبه اجرایی ندارد.
      </div>

      {/* Filter by Specialty */}
      <WireframeSection title="فیلتر و جستجوی پزشک">
        <div className="wf-grid-2">
          <WireframeInput
            type="select"
            label="انتخاب تخصص پزشکی مورد نظر"
            name="specialty"
            value={selectedSpecialty}
            onChange={(e) => setSelectedSpecialty(e.target.value)}
            options={[
              'همه تخصص‌ها',
              'قلب و عروق',
              'غدد و متابولیسم',
              'مغز و اعصاب',
              'سالمندان'
            ]}
          />

          <WireframeInput
            label="جستجوی نام پزشک یا مرکز درمانی"
            placeholder="مثال: دکتر فرهادی..."
          />
        </div>
      </WireframeSection>

      {/* Doctor Cards List */}
      <WireframeSection title={`لیست پزشکان (${filteredDoctors.length} پزشک)`}>
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {filteredDoctors.map((doc) => (
            <WireframeCard key={doc.id}>
              <div className="wf-flex-between" style={{ flexWrap: 'wrap', gap: '16px' }}>
                {/* Doctor Avatar and Bio */}
                <div style={{ display: 'flex', gap: '16px', alignItems: 'center' }}>
                  <div
                    className="wf-avatar-box"
                    style={{ width: '64px', height: '64px', fontSize: '1.25rem' }}
                  >
                    پزشک
                  </div>

                  <div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                      <h3 style={{ fontSize: 'var(--font-size-xl)', fontWeight: '800' }}>
                        {doc.name}
                      </h3>
                      <span className="wf-tag wf-tag-active">{doc.specialty}</span>
                      <span className="wf-tag">{doc.medicalCode}</span>
                    </div>

                    <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '4px' }}>
                      {doc.experience} | وابستگی: {doc.hospital}
                    </p>

                    <div style={{ fontSize: 'var(--font-size-xs)', marginTop: '6px', display: 'flex', gap: '12px' }}>
                      <span><strong>امکان ویزیت:</strong> {doc.visitTypes}</span>
                      <span>|</span>
                      <span><strong>نزدیک‌ترین نوبت آزاد:</strong> {doc.nextAvailable}</span>
                    </div>
                  </div>
                </div>

                {/* Booking Action */}
                <div>
                  <WireframeButton
                    variant="primary"
                    size="lg"
                    onClick={() => handleSelectDoctor(doc)}
                  >
                    مشاهده زمان‌ها و انتخاب نوبت »
                  </WireframeButton>
                </div>
              </div>
            </WireframeCard>
          ))}
        </div>
      </WireframeSection>
    </div>
  );
}
