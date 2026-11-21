import React, { useState } from 'react';
import { WireframeLayout } from './components/common';

// Patient Features (B1-08)
import PatientDashboardWireframe from './features/patient/PatientDashboardWireframe';
import MyScheduleWireframe from './features/patient/MyScheduleWireframe';

// Reminders & Auth Features (B1-09 & B2-08)
import RemindersListPage from './features/reminders/RemindersListPage';
import CreateReminderWireframe from './features/reminders/CreateReminderWireframe';
import EditReminderWireframe from './features/reminders/EditReminderWireframe';
import ReminderDraftConfirmationWireframe from './features/reminders/ReminderDraftConfirmationWireframe';
import LoginWireframe from './features/auth/LoginWireframe';
import RegisterWireframe from './features/auth/RegisterWireframe';
import PasswordResetWireframe from './features/auth/PasswordResetWireframe';

// Doctor & Appointment Features (B1-10)
import DoctorDashboardWireframe from './features/doctor/DoctorDashboardWireframe';
import ManageDoctorAvailabilityWireframe from './features/doctor/ManageDoctorAvailabilityWireframe';
import DoctorSelectionWireframe from './features/appointments/DoctorSelectionWireframe';
import AppointmentBookingWireframe from './features/appointments/AppointmentBookingWireframe';
import AppointmentSummaryWireframe from './features/appointments/AppointmentSummaryWireframe';

// Initial Assessment Features (B1-10 F)
import InitialAssessmentQuestionnaireWireframe from './features/assessment/InitialAssessmentQuestionnaireWireframe';
import InitialAssessmentResultWireframe from './features/assessment/InitialAssessmentResultWireframe';

// Accessibility Guidelines (B1-11)
import AccessibilityGuidelinesWireframe from './features/accessibility/AccessibilityGuidelinesWireframe';

// Settings (B1-08)
import SettingsWireframe from './features/settings/SettingsWireframe';

export default function App() {
  const [activeScreen, setActiveScreen] = useState('patient-dashboard');
  const [role, setRole] = useState('patient'); // 'patient' | 'doctor'
  const [viewportMode, setViewportMode] = useState('desktop'); // 'desktop' | 'mobile'

  // Shared prototype state for realistic user flows
  const [selectedDoctor, setSelectedDoctor] = useState(null);
  const [bookingDetails, setBookingDetails] = useState(null);
  const [symptomsData, setSymptomsData] = useState(null);
  const [activeReminderId, setActiveReminderId] = useState(null);

  const screensList = [
    // Patient Flow
    { id: 'patient-dashboard', category: 'بیمار', title: 'داشبورد اصلی بیمار (B1-08 / B2-07)' },
    { id: 'reminders-list', category: 'یادآورها', title: 'لیست کامل یادآورها (B2-08)' },
    { id: 'reminder-create', category: 'یادآورها', title: 'ایجاد یادآور جدید (B1-09 A)' },
    { id: 'reminder-edit', category: 'یادآورها', title: 'ویرایش یادآور دارویی (B1-09 B)' },
    { id: 'reminder-draft-confirm', category: 'یادآورها', title: 'تأیید پیش‌نویس استخراج‌شده (B1-09 C)' },
    { id: 'my-schedule', category: 'بیمار', title: 'برنامه من / تقویم سلامت' },
    
    // Auth Flow
    { id: 'login', category: 'احراز هویت', title: 'صفحه ورود به سامانه (B1-09 D)' },
    { id: 'register', category: 'احراز هویت', title: 'صفحه ثبت‌نام ۳ مرحله‌ای با کد ایمیل (B1-09 E)' },
    { id: 'reset-password', category: 'احراز هویت', title: 'بازیابی رمز عبور (کد یک‌بار مصرف ایمیل)' },

    // Doctor Flow
    { id: 'doctor-dashboard', category: 'پزشک', title: 'داشبورد و میز کار پزشک (B1-10 A)' },
    { id: 'doctor-availability', category: 'پزشک', title: 'مدیریت ساعات حضور پزشک (B1-10 B)' },

    // Booking Flow
    { id: 'doctors-list', category: 'نوبت‌دهی', title: 'لیست و انتخاب پزشکان (B1-10 C)' },
    { id: 'appointment-booking', category: 'نوبت‌دهی', title: 'رزرو نوبت حضوری/مجازی (B1-10 D)' },
    { id: 'appointment-summary', category: 'نوبت‌دهی', title: 'خلاصه و پیش‌نمایش نوبت (B1-10 E)' },

    // Initial Assessment Flow
    { id: 'initial-assessment', category: 'ارزیابی علائم', title: 'پرسشنامه ارزیابی اولیه علائم' },
    { id: 'assessment-result', category: 'ارزیابی علائم', title: 'نتیجه ارزیابی اولیه (B1-10 F)' },

    // Guidelines & Settings
    { id: 'accessibility-guidelines', category: 'طراحی', title: 'راهنمای دسترسی‌پذیری (B1-11)' },
    { id: 'settings', category: 'عمومی', title: 'تنظیمات حساب کاربری' }
  ];

  const handleNavigate = (screenId, params) => {
    setActiveScreen(screenId);
    if (params && params.reminderId) {
      setActiveReminderId(params.reminderId);
    } else if (screenId === 'reminder-create') {
      setActiveReminderId(null);
    }
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  const handleRoleChange = (newRole) => {
    setRole(newRole);
    if (newRole === 'doctor' && activeScreen === 'patient-dashboard') {
      setActiveScreen('doctor-dashboard');
    } else if (newRole === 'patient' && activeScreen === 'doctor-dashboard') {
      setActiveScreen('patient-dashboard');
    }
  };

  const renderActiveScreen = () => {
    switch (activeScreen) {
      // Patient Screens
      case 'patient-dashboard':
        return <PatientDashboardWireframe onNavigate={handleNavigate} />;
      case 'my-schedule':
        return <MyScheduleWireframe onNavigate={handleNavigate} />;

      // Reminder Screens
      case 'reminders-list':
        return <RemindersListPage onNavigate={handleNavigate} />;
      case 'reminder-create':
        return <CreateReminderWireframe onNavigate={handleNavigate} />;
      case 'reminder-edit':
        return <EditReminderWireframe onNavigate={handleNavigate} reminderId={activeReminderId} />;
      case 'reminder-draft-confirm':
        return <ReminderDraftConfirmationWireframe onNavigate={handleNavigate} />;

      // Auth Screens
      case 'login':
        return (
          <LoginWireframe
            onNavigate={handleNavigate}
            onRoleChange={handleRoleChange}
          />
        );
      case 'register':
        return (
          <RegisterWireframe
            onNavigate={handleNavigate}
            onRoleChange={handleRoleChange}
          />
        );
      case 'reset-password':
        return (
          <PasswordResetWireframe
            onNavigate={handleNavigate}
            onRoleChange={handleRoleChange}
          />
        );

      // Doctor Screens
      case 'doctor-dashboard':
        return <DoctorDashboardWireframe onNavigate={handleNavigate} />;
      case 'doctor-availability':
        return <ManageDoctorAvailabilityWireframe onNavigate={handleNavigate} />;

      // Appointment Screens
      case 'doctors-list':
        return (
          <DoctorSelectionWireframe
            onNavigate={handleNavigate}
            onSelectDoctor={(doc) => setSelectedDoctor(doc)}
          />
        );
      case 'appointment-booking':
        return (
          <AppointmentBookingWireframe
            onNavigate={handleNavigate}
            selectedDoctor={selectedDoctor}
            onBookingDetails={(details) => setBookingDetails(details)}
          />
        );
      case 'appointment-summary':
        return (
          <AppointmentSummaryWireframe
            onNavigate={handleNavigate}
            bookingDetails={bookingDetails}
          />
        );

      // Initial Assessment Screens
      case 'initial-assessment':
        return (
          <InitialAssessmentQuestionnaireWireframe
            onNavigate={handleNavigate}
            onSubmitSymptoms={(data) => setSymptomsData(data)}
          />
        );
      case 'assessment-result':
        return (
          <InitialAssessmentResultWireframe
            onNavigate={handleNavigate}
            symptomsData={symptomsData}
          />
        );

      // Accessibility & Settings
      case 'accessibility-guidelines':
        return <AccessibilityGuidelinesWireframe onNavigate={handleNavigate} />;
      case 'settings':
        return <SettingsWireframe onNavigate={handleNavigate} role={role} />;

      default:
        return <PatientDashboardWireframe onNavigate={handleNavigate} />;
    }
  };

  return (
    <WireframeLayout
      activeScreen={activeScreen}
      onNavigate={handleNavigate}
      role={role}
      onRoleChange={handleRoleChange}
      viewportMode={viewportMode}
      onToggleViewport={setViewportMode}
      screensList={screensList}
    >
      {renderActiveScreen()}
    </WireframeLayout>
  );
}
