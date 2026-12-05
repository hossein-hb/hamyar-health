import React, { useEffect, useState } from 'react';
import { Box, CircularProgress } from '@mui/material';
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

const protectedScreens = new Set(['patient-dashboard', 'my-schedule', 'reminders-list', 'reminder-create', 'reminder-edit', 'reminder-draft-confirm', 'doctors-list', 'appointment-booking', 'appointment-summary', 'doctor-dashboard', 'doctor-availability', 'initial-assessment', 'assessment-result', 'settings', 'accessibility-guidelines']);
const paths = { login: '/login', register: '/register', 'reset-password': '/reset-password', 'patient-dashboard': '/dashboard', 'my-schedule': '/schedule', 'reminders-list': '/reminders', 'reminder-create': '/reminders/new', 'reminder-edit': '/reminders/edit', 'reminder-draft-confirm': '/reminders/draft', 'doctors-list': '/doctors', 'appointment-booking': '/appointments/book', 'appointment-summary': '/appointments/summary', 'doctor-dashboard': '/doctor', 'doctor-availability': '/doctor/availability', 'initial-assessment': '/assessment', 'assessment-result': '/assessment/result', settings: '/settings', 'accessibility-guidelines': '/accessibility' };
const screenForPath = (pathname) => Object.entries(paths).find(([, path]) => path === pathname)?.[0] || (pathname === '/' ? 'login' : 'not-found');

export default function App() {
  const [currentUser, setCurrentUser] = useState(() => authService.getCurrentUser());
  const [activeScreen, setActiveScreen] = useState(() => screenForPath(window.location.pathname));
  const [elderlyMode, setElderlyMode] = useState(false);
  const [authReady, setAuthReady] = useState(false);
  useEffect(() => {
    let alive = true;
    const unsubscribe = authService.subscribe(setCurrentUser);
    authService.restoreSession().finally(() => { if (alive) setAuthReady(true); });
    const syncPath = () => setActiveScreen(screenForPath(window.location.pathname));
    window.addEventListener('popstate', syncPath);
    return () => { alive = false; unsubscribe(); window.removeEventListener('popstate', syncPath); };
  }, []);
  const navigate = (screenId, params = {}) => {
    setActiveScreen(screenId);
    const path = paths[screenId] || '/not-found';
    if (window.location.pathname !== path) window.history.pushState({ ...params, screenId }, '', path);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };
  useEffect(() => {
    if (!authReady) return;
    if (protectedScreens.has(activeScreen) && !currentUser) navigate('login');
    else if (['login', 'register', 'reset-password'].includes(activeScreen) && currentUser) navigate(currentUser.role === 'DOCTOR' ? 'doctor-dashboard' : 'patient-dashboard');
  }, [authReady, currentUser, activeScreen]);
  const handleLogout = async () => { await authService.logout(); navigate('login'); };
  const role = currentUser?.role === 'DOCTOR' ? 'doctor' : 'patient';
  const renderScreen = () => {
    switch (activeScreen) {
      case 'login': return <LoginPage onNavigate={navigate} />;
      case 'register': return <RegisterPage onNavigate={navigate} />;
      case 'reset-password': return <PasswordResetPage onNavigate={navigate} />;
      case 'patient-dashboard': return <PatientDashboardPage onNavigate={navigate} />;
      case 'my-schedule': return <MySchedulePage />;
      case 'reminders-list': case 'reminder-create': case 'reminder-edit': case 'reminder-draft-confirm': return <RemindersPage />;
      case 'doctors-list': case 'appointment-booking': case 'appointment-summary': return <DoctorBookingPage />;
      case 'doctor-dashboard': case 'doctor-availability': return <DoctorDashboardPage />;
      case 'initial-assessment': case 'assessment-result': return <AssessmentPage onNavigate={navigate} />;
      case 'settings': return <SettingsPage elderlyMode={elderlyMode} onToggleElderlyMode={() => setElderlyMode((v) => !v)} />;
      case 'accessibility-guidelines': return <AccessibilityPage />;
      default: return <Box sx={{ p: 4, textAlign: 'center' }}>صفحه موردنظر پیدا نشد.</Box>;
    }
  };
  const publicScreen = ['login', 'register', 'reset-password', 'not-found'].includes(activeScreen);
  return <ThemeRegistry elderlyMode={elderlyMode}>{!authReady ? <Box sx={{ minHeight: '100vh', display: 'grid', placeItems: 'center' }}><CircularProgress aria-label="در حال بررسی نشست" /></Box> : publicScreen ? <Box component="main" sx={{ minHeight: '100vh', display: 'grid', alignItems: 'center', p: { xs: 2, sm: 4 } }}>{renderScreen()}</Box> : <AppShell activeScreen={activeScreen} onNavigate={navigate} currentUser={currentUser} role={role} elderlyMode={elderlyMode} onToggleElderlyMode={() => setElderlyMode((v) => !v)} onLogout={handleLogout}>{renderScreen()}</AppShell>}</ThemeRegistry>;
}
