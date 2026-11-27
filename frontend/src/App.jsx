import React, { useEffect, useState } from 'react';
import { ThemeRegistry } from './theme/ThemeRegistry';
import { AppShell } from './components/layout/AppShell';
import { authService } from './services/authService';

import LoginPage from './features/auth/LoginPage';
import RegisterPage from './features/auth/RegisterPage';
import PasswordResetPage from './features/auth/PasswordResetPage';
import PatientDashboardPage from './features/patient/PatientDashboardPage';
import MySchedulePage from './features/patient/MySchedulePage';
import RemindersPage from './features/reminders/RemindersPage';
import DoctorBookingPage from './features/appointments/DoctorBookingPage';
import DoctorDashboardPage from './features/doctor/DoctorDashboardPage';
import AssessmentPage from './features/assessment/AssessmentPage';
import SettingsPage from './features/settings/SettingsPage';
import AccessibilityPage from './features/accessibility/AccessibilityPage';

export default function App() {
  const [currentUser, setCurrentUser] = useState(() => authService.getCurrentUser());
  const [role, setRole] = useState(() =>
    authService.getCurrentUser()?.role === 'DOCTOR' ? 'doctor' : 'patient'
  );
  const [activeScreen, setActiveScreen] = useState(() =>
    authService.getCurrentUser()
      ? authService.getCurrentUser()?.role === 'DOCTOR'
        ? 'doctor-dashboard'
        : 'patient-dashboard'
      : 'login'
  );
  const [elderlyMode, setElderlyMode] = useState(false);

  useEffect(() => {
    const unsubscribe = authService.subscribe((user) => {
      setCurrentUser(user);
      if (user) {
        setRole(user.role === 'DOCTOR' ? 'doctor' : 'patient');
      }
    });
    return unsubscribe;
  }, []);

  const handleNavigate = (screenId) => {
    setActiveScreen(screenId);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  const handleLogout = async () => {
    await authService.logout();
    setActiveScreen('login');
  };

  const renderScreen = () => {
    switch (activeScreen) {
      case 'login':
        return <LoginPage onNavigate={handleNavigate} onRoleChange={setRole} />;
      case 'register':
        return <RegisterPage onNavigate={handleNavigate} onRoleChange={setRole} />;
      case 'reset-password':
        return <PasswordResetPage onNavigate={handleNavigate} />;
      case 'patient-dashboard':
        return <PatientDashboardPage onNavigate={handleNavigate} />;
      case 'my-schedule':
        return <MySchedulePage />;
      case 'reminders-list':
      case 'reminder-create':
      case 'reminder-edit':
      case 'reminder-draft-confirm':
        return <RemindersPage />;
      case 'doctors-list':
      case 'appointment-booking':
      case 'appointment-summary':
        return <DoctorBookingPage />;
      case 'doctor-dashboard':
      case 'doctor-availability':
        return <DoctorDashboardPage />;
      case 'initial-assessment':
      case 'assessment-result':
        return <AssessmentPage onNavigate={handleNavigate} />;
      case 'settings':
        return (
          <SettingsPage
            elderlyMode={elderlyMode}
            onToggleElderlyMode={() => setElderlyMode((prev) => !prev)}
          />
        );
      case 'accessibility-guidelines':
        return <AccessibilityPage />;
      default:
        return <PatientDashboardPage onNavigate={handleNavigate} />;
    }
  };

  return (
    <ThemeRegistry elderlyMode={elderlyMode}>
      <AppShell
        activeScreen={activeScreen}
        onNavigate={handleNavigate}
        currentUser={currentUser}
        role={role}
        elderlyMode={elderlyMode}
        onToggleElderlyMode={() => setElderlyMode((prev) => !prev)}
        onLogout={handleLogout}
      >
        {renderScreen()}
      </AppShell>
    </ThemeRegistry>
  );
}
