import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Box, Button, CircularProgress, Stack } from '@mui/material';
import { ThemeRegistry } from './theme/ThemeRegistry';
import { AppShell } from './components/layout/AppShell';
import { ErrorState } from './components/common/StateFeedback';
import { authService } from './services/authService';
import { userService } from './services/userService';
import { appointmentService } from './services/appointmentService';
import { extractErrorMessage } from './utils/errorUtils';
import LoginPage from './features/auth/LoginPage';
import RegisterPage from './features/auth/RegisterPage';
import PasswordResetPage from './features/auth/PasswordResetPage';
import PatientDashboardPage from './features/patient/PatientDashboardPage';
import SeniorDashboardPage from './features/patient/SeniorDashboardPage';
import MySchedulePage from './features/patient/MySchedulePage';
import RemindersPage from './features/reminders/RemindersPage';
import DoctorBookingPage from './features/appointments/DoctorBookingPage';
import DoctorDashboardPage from './features/doctor/DoctorDashboardPage';
import DoctorPendingVerificationPage from './features/doctor/DoctorPendingVerificationPage';
import AdminDashboardPage from './features/admin/AdminDashboardPage';
import AssessmentPage from './features/assessment/AssessmentPage';
import SettingsPage from './features/settings/SettingsPage';
import AccessibilityPage from './features/accessibility/AccessibilityPage';

const protectedScreens = new Set([
  'patient-dashboard',
  'senior-dashboard',
  'my-schedule',
  'reminders-list',
  'reminder-create',
  'reminder-edit',
  'reminder-draft-confirm',
  'doctors-list',
  'appointment-booking',
  'appointment-summary',
  'doctor-dashboard',
  'doctor-availability',
  'admin-dashboard',
  'initial-assessment',
  'assessment-result',
  'settings',
  'accessibility-guidelines'
]);

const paths = {
  login: '/login',
  register: '/register',
  'reset-password': '/reset-password',
  'patient-dashboard': '/dashboard',
  'senior-dashboard': '/senior',
  'my-schedule': '/schedule',
  'reminders-list': '/reminders',
  'reminder-create': '/reminders/new',
  'reminder-edit': '/reminders/edit',
  'reminder-draft-confirm': '/reminders/draft',
  'doctors-list': '/doctors',
  'appointment-booking': '/appointments/book',
  'appointment-summary': '/appointments/summary',
  'doctor-dashboard': '/doctor',
  'doctor-availability': '/doctor/availability',
  'admin-dashboard': '/admin',
  'initial-assessment': '/assessment',
  'assessment-result': '/assessment/result',
  settings: '/settings',
  'accessibility-guidelines': '/accessibility'
};

const patientAllowedScreens = new Set([
  'patient-dashboard',
  'senior-dashboard',
  'my-schedule',
  'reminders-list',
  'reminder-create',
  'reminder-edit',
  'reminder-draft-confirm',
  'doctors-list',
  'appointment-booking',
  'appointment-summary',
  'initial-assessment',
  'assessment-result',
  'settings',
  'accessibility-guidelines'
]);

const doctorAllowedScreens = new Set([
  'doctor-dashboard',
  'doctor-availability',
  'reminders-list',
  'settings',
  'accessibility-guidelines'
]);

const adminAllowedScreens = new Set([
  'admin-dashboard',
  'settings',
  'accessibility-guidelines'
]);

const screenForPath = (pathname) =>
  Object.entries(paths).find(([, path]) => path === pathname)?.[0] ||
  (pathname === '/' ? 'login' : 'not-found');

const DEFAULT_PREFERENCES = {
  fontSize: 'MEDIUM',
  simpleMode: false,
  voiceEnabled: true,
  highContrast: false,
  reminderLeadTimeMinutes: 60
};

export default function App() {
  const [currentUser, setCurrentUser] = useState(() => authService.getCurrentUser());
  const [activeScreen, setActiveScreen] = useState(() => screenForPath(window.location.pathname));
  const [preferences, setPreferences] = useState(DEFAULT_PREFERENCES);
  const [prefsLoadedForUserId, setPrefsLoadedForUserId] = useState(null);
  const [authReady, setAuthReady] = useState(false);

  // Doctor verification guard state
  const [doctorProfile, setDoctorProfile] = useState(null);
  const [doctorStatusLoading, setDoctorStatusLoading] = useState(false);
  const [doctorStatusError, setDoctorStatusError] = useState('');

  useEffect(() => {
    let alive = true;
    const unsubscribe = authService.subscribe((nextUser) => {
      setCurrentUser(nextUser);
      if (!nextUser) {
        setPreferences(DEFAULT_PREFERENCES);
        setPrefsLoadedForUserId(null);
        setDoctorProfile(null);
        setDoctorStatusError('');
      }
    });
    authService.restoreSession().finally(() => {
      if (alive) setAuthReady(true);
    });
    const syncPath = () => setActiveScreen(screenForPath(window.location.pathname));
    window.addEventListener('popstate', syncPath);
    return () => {
      alive = false;
      unsubscribe();
      window.removeEventListener('popstate', syncPath);
    };
  }, []);

  const loadDoctorStatus = useCallback(async () => {
    if (!currentUser || currentUser.role !== 'DOCTOR') return;
    setDoctorStatusLoading(true);
    setDoctorStatusError('');
    try {
      const profile = await appointmentService.getDoctorOwnProfile();
      setDoctorProfile(profile);
    } catch (err) {
      setDoctorProfile(null);
      setDoctorStatusError(extractErrorMessage(err, 'امکان بررسی وضعیت تأیید پزشک وجود ندارد.'));
    } finally {
      setDoctorStatusLoading(false);
    }
  }, [currentUser?.id, currentUser?.role]);

  useEffect(() => {
    if (!authReady || !currentUser) return;

    if (currentUser.role === 'DOCTOR') {
      setPreferences(DEFAULT_PREFERENCES);
      setPrefsLoadedForUserId(currentUser.id);
      loadDoctorStatus();
      return;
    }

    setDoctorProfile(null);
    setDoctorStatusError('');

    let alive = true;
    userService
      .getPreferences()
      .then((loaded) => {
        if (!alive) return;
        setPreferences(loaded);
        setPrefsLoadedForUserId(currentUser.id);
      })
      .catch(() => {
        if (!alive) return;
        setPreferences(DEFAULT_PREFERENCES);
        setPrefsLoadedForUserId(currentUser.id);
      });

    return () => {
      alive = false;
    };
  }, [authReady, currentUser?.id, currentUser?.role, loadDoctorStatus]);

  const navigate = useCallback((screenId, params = {}) => {
    setActiveScreen(screenId);
    const path = paths[screenId] || '/not-found';
    if (window.location.pathname !== path) {
      window.history.pushState({ ...params, screenId }, '', path);
    }
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }, []);

  const defaultHomeForUser = useMemo(() => {
    if (!currentUser) return 'login';
    if (currentUser.role === 'DOCTOR') return 'doctor-dashboard';
    if (currentUser.role === 'ADMIN') return 'admin-dashboard';
    if (preferences.simpleMode) return 'senior-dashboard';
    return 'patient-dashboard';
  }, [currentUser, preferences.simpleMode]);

  useEffect(() => {
    if (!authReady) return;
    if (protectedScreens.has(activeScreen) && !currentUser) {
      navigate('login');
      return;
    }
    if (!currentUser) return;

    const prefsReady = currentUser.role !== 'PATIENT' || prefsLoadedForUserId === currentUser.id;
    if (!prefsReady) return;

    if (['login', 'register', 'reset-password'].includes(activeScreen)) {
      navigate(defaultHomeForUser);
      return;
    }

    if (currentUser.role === 'DOCTOR' && !doctorAllowedScreens.has(activeScreen)) {
      navigate('doctor-dashboard');
    } else if (currentUser.role === 'ADMIN' && !adminAllowedScreens.has(activeScreen)) {
      navigate('admin-dashboard');
    } else if (
      (currentUser.role === 'PATIENT' || currentUser.role === 'ELDERLY') &&
      !patientAllowedScreens.has(activeScreen)
    ) {
      navigate(defaultHomeForUser);
    } else if (
      currentUser.role === 'PATIENT' &&
      preferences.simpleMode &&
      activeScreen === 'patient-dashboard'
    ) {
      navigate('senior-dashboard');
    }
  }, [
    authReady,
    currentUser,
    activeScreen,
    preferences.simpleMode,
    prefsLoadedForUserId,
    defaultHomeForUser,
    navigate
  ]);

  const handleLogout = async () => {
    await authService.logout();
    setPreferences(DEFAULT_PREFERENCES);
    setPrefsLoadedForUserId(null);
    setDoctorProfile(null);
    setDoctorStatusError('');
    navigate('login');
  };

  const handleToggleElderlyMode = async () => {
    const nextSimpleMode = !preferences.simpleMode;
    const optimistic = {
      ...preferences,
      simpleMode: nextSimpleMode
    };
    setPreferences(optimistic);

    if (currentUser?.role === 'PATIENT') {
      if (nextSimpleMode && activeScreen === 'patient-dashboard') {
        navigate('senior-dashboard');
      } else if (!nextSimpleMode && activeScreen === 'senior-dashboard') {
        navigate('patient-dashboard');
      }
      try {
        const saved = await userService.updatePreferences(optimistic);
        setPreferences(saved);
      } catch {
        // Keep optimistic UI state; user can retry from Settings
      }
    }
  };

  const shellRole =
    currentUser?.role === 'DOCTOR'
      ? 'doctor'
      : currentUser?.role === 'ADMIN'
      ? 'admin'
      : preferences.simpleMode
      ? 'senior'
      : 'patient';

  const renderScreen = () => {
    if (currentUser?.role === 'DOCTOR' && (activeScreen === 'doctor-dashboard' || activeScreen === 'doctor-availability')) {
      if (doctorStatusLoading) {
        return (
          <Box sx={{ minHeight: 320, display: 'grid', placeItems: 'center' }}>
            <CircularProgress aria-label="در حال بررسی وضعیت تأیید پزشک" />
          </Box>
        );
      }
      if (doctorStatusError) {
        return (
          <Stack spacing={2} sx={{ maxWidth: 560, mx: 'auto', py: 4 }}>
            <ErrorState message={doctorStatusError} onRetry={loadDoctorStatus} />
            <Button variant="outlined" color="inherit" onClick={handleLogout}>
              خروج از حساب
            </Button>
          </Stack>
        );
      }
      if (!doctorProfile || doctorProfile.verificationStatus !== 'VERIFIED') {
        return (
          <DoctorPendingVerificationPage
            status={doctorProfile?.verificationStatus === 'REJECTED' ? 'REJECTED' : 'PENDING'}
            rejectionReason={doctorProfile?.rejectionReason}
            doctorName={doctorProfile?.name || currentUser.fullName}
            onRefresh={loadDoctorStatus}
            onLogout={handleLogout}
          />
        );
      }
    }

    switch (activeScreen) {
      case 'login':
        return <LoginPage onNavigate={navigate} />;
      case 'register':
        return (
          <RegisterPage
            onNavigate={navigate}
            onSeniorModeActivated={() => {
              setPreferences((prev) => ({ ...prev, simpleMode: true }));
            }}
          />
        );
      case 'reset-password':
        return <PasswordResetPage onNavigate={navigate} />;
      case 'patient-dashboard':
        return <PatientDashboardPage onNavigate={navigate} />;
      case 'senior-dashboard':
        return <SeniorDashboardPage onNavigate={navigate} />;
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
        return <DoctorDashboardPage initialSection="overview" />;
      case 'doctor-availability':
        return <DoctorDashboardPage initialSection="availability" />;
      case 'admin-dashboard':
        return <AdminDashboardPage />;
      case 'initial-assessment':
      case 'assessment-result':
        return <AssessmentPage onNavigate={navigate} />;
      case 'settings':
        return (
          <SettingsPage
            elderlyMode={preferences.simpleMode}
            onToggleElderlyMode={handleToggleElderlyMode}
            preferences={preferences}
            onPreferencesUpdated={(updated) => setPreferences(updated)}
          />
        );
      case 'accessibility-guidelines':
        return <AccessibilityPage />;
      default:
        return <Box sx={{ p: 4, textAlign: 'center' }}>صفحه موردنظر پیدا نشد.</Box>;
    }
  };

  const publicScreen = ['login', 'register', 'reset-password', 'not-found'].includes(activeScreen);

  return (
    <ThemeRegistry
      elderlyMode={preferences.simpleMode}
      fontSize={preferences.fontSize}
      highContrast={preferences.highContrast}
    >
      {!authReady ? (
        <Box sx={{ minHeight: '100vh', display: 'grid', placeItems: 'center' }}>
          <CircularProgress aria-label="در حال بررسی نشست" />
        </Box>
      ) : publicScreen ? (
        <Box component="main" sx={{ minHeight: '100vh', display: 'grid', alignItems: 'center', p: { xs: 2, sm: 4 } }}>
          {renderScreen()}
        </Box>
      ) : (
        <AppShell
          activeScreen={activeScreen}
          onNavigate={navigate}
          currentUser={currentUser}
          role={shellRole}
          elderlyMode={preferences.simpleMode}
          onToggleElderlyMode={handleToggleElderlyMode}
          onLogout={handleLogout}
        >
          {renderScreen()}
        </AppShell>
      )}
    </ThemeRegistry>
  );
}
