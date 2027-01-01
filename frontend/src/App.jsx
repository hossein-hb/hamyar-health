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
import MySchedulePage from './features/patient/MySchedulePage';
import RemindersPage from './features/reminders/RemindersPage';
import ApiExplorerPage from './features/api/ApiExplorerPage';
import DoctorBookingPage from './features/appointments/DoctorBookingPage';
import AppointmentDetailPage from './features/appointments/AppointmentDetailPage';
import DoctorProfilePage from './features/doctors/DoctorProfilePage';
import WalletPage from './features/wallet/WalletPage';
import DoctorDashboardPage from './features/doctor/DoctorDashboardPage';
import DoctorPricingPage from './features/doctor/DoctorPricingPage';
import DoctorWalletPage from './features/doctor/DoctorWalletPage';
import DoctorPendingVerificationPage from './features/doctor/DoctorPendingVerificationPage';
import AdminDashboardPage from './features/admin/AdminDashboardPage';
import AdminPaymentsPage from './features/admin/AdminPaymentsPage';
import AdminTransactionsPage from './features/admin/AdminTransactionsPage';
import AdminRefundRequestsPage from './features/admin/AdminRefundRequestsPage';
import AdminFinancePage from './features/admin/AdminFinancePage';
import AdminCancellationPolicyPage from './features/admin/AdminCancellationPolicyPage';
import AdminScenariosPage from './features/admin/AdminScenariosPage';
import AdminUsersPage from './features/admin/AdminUsersPage';
import AdminTicketListPage from './features/admin/AdminTicketListPage';
import AdminTicketDetailPage from './features/admin/AdminTicketDetailPage';
import AdminAppointmentsPage from './features/admin/AdminAppointmentsPage';
import AssessmentPage from './features/assessment/AssessmentPage';
import AssistantPage from './features/assistant/AssistantPage';
import SettingsPage from './features/settings/SettingsPage';
import AccessibilityPage from './features/accessibility/AccessibilityPage';
import TicketListPage from './features/tickets/TicketListPage';
import TicketNewPage from './features/tickets/TicketNewPage';
import TicketDetailPage from './features/tickets/TicketDetailPage';
import NotificationsPage from './features/notifications/NotificationsPage';

const protectedScreens = new Set([
  'patient-dashboard',
  'my-schedule',
  'reminders-list',
  'notifications',
  'tickets-list',
  'ticket-new',
  'ticket-detail',
  'doctors-list',
  'appointment-booking',
  'appointment-summary',
  'appointment-detail',
  'doctor-profile',
  'wallet',
  'doctor-dashboard',
  'doctor-availability',
  'doctor-pricing',
  'doctor-wallet',
  'admin-dashboard',
  'admin-users',
  'admin-doctors',
  'admin-reviews',
  'admin-specialties',
  'admin-commission',
  'admin-payments',
  'admin-transactions',
  'admin-refund-requests',
  'admin-finance',
  'admin-cancellation-policy',
  'admin-scenarios',
  'admin-tickets',
  'admin-ticket-detail',
  'admin-appointments',
  'initial-assessment',
  'assessment-result',
  'assistant',
  'settings',
  'accessibility-guidelines',
  'api-explorer'
]);

const paths = {
  login: '/login',
  register: '/register',
  'reset-password': '/reset-password',
  'patient-dashboard': '/dashboard',
  'my-schedule': '/schedule',
  'reminders-list': '/reminders',
  notifications: '/notifications',
  'tickets-list': '/tickets',
  'ticket-new': '/tickets/new',
  'doctors-list': '/doctors',
  'appointment-booking': '/appointments/book',
  'appointment-summary': '/appointments/summary',
  wallet: '/wallet',
  'doctor-dashboard': '/doctor',
  'doctor-availability': '/doctor/availability',
  'doctor-pricing': '/doctor/pricing',
  'doctor-wallet': '/doctor/wallet',
  'admin-dashboard': '/admin',
  'admin-users': '/admin/users',
  'admin-doctors': '/admin/doctors',
  'admin-reviews': '/admin/reviews',
  'admin-specialties': '/admin/specialties',
  'admin-commission': '/admin/commission',
  'admin-payments': '/admin/payments',
  'admin-transactions': '/admin/transactions',
  'admin-refund-requests': '/admin/refund-requests',
  'admin-finance': '/admin/finance',
  'admin-cancellation-policy': '/admin/cancellation-policy',
  'admin-scenarios': '/admin/scenarios',
  'admin-tickets': '/admin/tickets',
  'admin-appointments': '/admin/appointments',
  'initial-assessment': '/assessment',
  'assessment-result': '/assessment/result',
  'assistant': '/assistant',
  settings: '/settings',
  'accessibility-guidelines': '/accessibility',
  'api-explorer': '/api-explorer'
};

const patientAllowedScreens = new Set([
  'patient-dashboard',
  'my-schedule',
  'reminders-list',
  'notifications',
  'tickets-list',
  'ticket-new',
  'ticket-detail',
  'doctors-list',
  'appointment-booking',
  'appointment-summary',
  'appointment-detail',
  'doctor-profile',
  'wallet',
  'initial-assessment',
  'assessment-result',
  'assistant',
  'settings',
  'accessibility-guidelines',
  'api-explorer'
]);

const doctorAllowedScreens = new Set([
  'doctor-dashboard',
  'doctor-availability',
  'doctor-pricing',
  'doctor-wallet',
  'appointment-detail',
  'reminders-list',
  'notifications',
  'tickets-list',
  'ticket-new',
  'ticket-detail',
  'settings',
  'accessibility-guidelines',
  'api-explorer'
]);

const adminAllowedScreens = new Set([
  'admin-dashboard',
  'admin-users',
  'admin-doctors',
  'admin-reviews',
  'admin-specialties',
  'admin-commission',
  'admin-payments',
  'admin-transactions',
  'admin-refund-requests',
  'admin-finance',
  'admin-cancellation-policy',
  'admin-scenarios',
  'admin-tickets',
  'admin-ticket-detail',
  'admin-appointments',
  'notifications',
  'settings',
  'accessibility-guidelines',
  'api-explorer'
]);

const TICKET_NEW_QUERY_KEYS = [
  'category',
  'appointmentId',
  'walletTransactionId',
  'doctorFinancialTransactionId'
];

const ADMIN_TICKET_QUERY_KEYS = [
  'status',
  'category',
  'issueType',
  'userRole',
  'priority',
  'assignedToMe',
  'unassigned',
  'q',
  'sort',
  'page'
];

const ADMIN_APPOINTMENT_QUERY_KEYS = [
  'status',
  'from',
  'to',
  'patientId',
  'doctorId',
  'page'
];

const ADMIN_TRANSACTION_QUERY_KEYS = [
  'purpose',
  'status',
  'from',
  'to',
  'userId',
  'doctorId',
  'appointmentId',
  'q',
  'page'
];

const resolveRoute = (pathname, search = '', state = null) => {
  const exact = Object.entries(paths).find(([, path]) => path === pathname);
  if (exact) {
    if (exact[0] === 'ticket-new') {
      const params = {};
      if (state && typeof state === 'object') {
        TICKET_NEW_QUERY_KEYS.forEach((key) => {
          if (state[key] !== undefined && state[key] !== null) params[key] = state[key];
        });
      }
      const query = new URLSearchParams(search || '');
      TICKET_NEW_QUERY_KEYS.forEach((key) => {
        const value = query.get(key);
        if (value !== null) params[key] = value;
      });
      return { screen: 'ticket-new', params };
    }
    if (exact[0] === 'admin-tickets') {
      const params = {};
      const query = new URLSearchParams(search || '');
      ADMIN_TICKET_QUERY_KEYS.forEach((key) => {
        const value = query.get(key);
        if (value !== null) params[key] = value;
      });
      return { screen: 'admin-tickets', params };
    }
    if (exact[0] === 'admin-appointments') {
      const params = {};
      const query = new URLSearchParams(search || '');
      ADMIN_APPOINTMENT_QUERY_KEYS.forEach((key) => {
        const value = query.get(key);
        if (value !== null) params[key] = value;
      });
      return { screen: 'admin-appointments', params };
    }
    if (exact[0] === 'admin-transactions') {
      const params = {};
      const query = new URLSearchParams(search || '');
      ADMIN_TRANSACTION_QUERY_KEYS.forEach((key) => {
        const value = query.get(key);
        if (value !== null) params[key] = value;
      });
      return { screen: 'admin-transactions', params };
    }
    if (exact[0] === 'doctors-list') {
      const params = {};
      const query = new URLSearchParams(search || '');
      const raw = query.get('specialtyId');
      const specialtyId = Number(raw);
      if (raw !== null && Number.isSafeInteger(specialtyId) && specialtyId > 0) {
        params.specialtyId = specialtyId;
      }
      return { screen: 'doctors-list', params };
    }
    if (exact[0] === 'wallet') {
      const params = {};
      const query = new URLSearchParams(search || '');
      const stateValue =
        state && typeof state === 'object' && state.returnAppointmentId !== undefined
          ? state.returnAppointmentId
          : null;
      const raw = query.get('returnAppointmentId') ?? stateValue;
      const id = Number(raw);
      if (raw !== null && raw !== undefined && raw !== '' && Number.isSafeInteger(id) && id > 0) {
        params.returnAppointmentId = id;
      }
      return { screen: 'wallet', params };
    }
    return { screen: exact[0], params: {} };
  }
  const adminDetailMatch = pathname.match(/^\/admin\/tickets\/(\d+)$/);
  if (adminDetailMatch) {
    const id = Number(adminDetailMatch[1]);
    if (Number.isSafeInteger(id) && id > 0) {
      const params = { id };
      if (state && typeof state === 'object' && typeof state.returnQuery === 'string') {
        params.returnQuery = state.returnQuery;
      }
      return { screen: 'admin-ticket-detail', params };
    }
  }
  const appointmentDetailMatch = pathname.match(/^\/appointments\/(\d+)$/);
  if (appointmentDetailMatch) {
    const id = Number(appointmentDetailMatch[1]);
    if (Number.isSafeInteger(id) && id > 0) {
      return { screen: 'appointment-detail', params: { id } };
    }
  }
  const doctorProfileMatch = pathname.match(/^\/doctors\/(\d+)$/);
  if (doctorProfileMatch) {
    const id = Number(doctorProfileMatch[1]);
    if (Number.isSafeInteger(id) && id > 0) {
      return { screen: 'doctor-profile', params: { id } };
    }
  }
  const detailMatch = pathname.match(/^\/tickets\/(\d+)$/);
  if (detailMatch) {
    const id = Number(detailMatch[1]);
    if (Number.isSafeInteger(id) && id > 0) return { screen: 'ticket-detail', params: { id } };
  }
  return { screen: pathname === '/' ? 'login' : 'not-found', params: {} };
};

const buildPath = (screenId, params = {}) => {
  if (screenId === 'admin-ticket-detail') {
    return params.id !== undefined && params.id !== null
      ? `/admin/tickets/${params.id}`
      : '/admin/tickets';
  }
  if (screenId === 'admin-tickets') {
    const query = new URLSearchParams();
    ADMIN_TICKET_QUERY_KEYS.forEach((key) => {
      if (params[key] !== undefined && params[key] !== null && params[key] !== '') {
        query.set(key, String(params[key]));
      }
    });
    const qs = query.toString();
    return `/admin/tickets${qs ? `?${qs}` : ''}`;
  }
  if (screenId === 'admin-appointments') {
    const query = new URLSearchParams();
    ADMIN_APPOINTMENT_QUERY_KEYS.forEach((key) => {
      if (params[key] !== undefined && params[key] !== null && params[key] !== '') {
        query.set(key, String(params[key]));
      }
    });
    const qs = query.toString();
    return `/admin/appointments${qs ? `?${qs}` : ''}`;
  }
  if (screenId === 'admin-transactions') {
    const query = new URLSearchParams();
    ADMIN_TRANSACTION_QUERY_KEYS.forEach((key) => {
      if (params[key] !== undefined && params[key] !== null && params[key] !== '') {
        query.set(key, String(params[key]));
      }
    });
    const qs = query.toString();
    return `/admin/transactions${qs ? `?${qs}` : ''}`;
  }
  if (screenId === 'ticket-detail') {
    return params.id !== undefined && params.id !== null ? `/tickets/${params.id}` : '/tickets';
  }
  if (screenId === 'ticket-new') {
    const query = new URLSearchParams();
    TICKET_NEW_QUERY_KEYS.forEach((key) => {
      if (params[key] !== undefined && params[key] !== null && params[key] !== '') {
        query.set(key, String(params[key]));
      }
    });
    const qs = query.toString();
    return `/tickets/new${qs ? `?${qs}` : ''}`;
  }
  if (screenId === 'doctors-list') {
    const query = new URLSearchParams();
    if (params.specialtyId !== undefined && params.specialtyId !== null && params.specialtyId !== '') {
      query.set('specialtyId', String(params.specialtyId));
    }
    const qs = query.toString();
    return `/doctors${qs ? `?${qs}` : ''}`;
  }
  if (screenId === 'appointment-detail') {
    return params.id !== undefined && params.id !== null
      ? `/appointments/${params.id}`
      : '/doctors';
  }
  if (screenId === 'doctor-profile') {
    return params.id !== undefined && params.id !== null
      ? `/doctors/${params.id}`
      : '/doctors';
  }
  if (screenId === 'wallet') {
    const query = new URLSearchParams();
    if (
      params.returnAppointmentId !== undefined &&
      params.returnAppointmentId !== null &&
      params.returnAppointmentId !== ''
    ) {
      query.set('returnAppointmentId', String(params.returnAppointmentId));
    }
    const qs = query.toString();
    return `/wallet${qs ? `?${qs}` : ''}`;
  }
  return paths[screenId] || '/not-found';
};

const DEFAULT_PREFERENCES = {
  fontSize: 'MEDIUM',
  simpleMode: false,
  voiceEnabled: true,
  highContrast: false,
};

export default function App() {
  const [currentUser, setCurrentUser] = useState(() => authService.getCurrentUser());
  const [route, setRoute] = useState(() =>
    resolveRoute(window.location.pathname, window.location.search, window.history.state)
  );
  const activeScreen = route.screen;
  const routeParams = route.params || {};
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
    const syncPath = () =>
      setRoute(
        resolveRoute(window.location.pathname, window.location.search, window.history.state)
      );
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
    setRoute({ screen: screenId, params });
    const path = buildPath(screenId, params);
    if (`${window.location.pathname}${window.location.search}` !== path) {
      window.history.pushState({ ...params, screenId }, '', path);
    }
    const reduceMotion =
      typeof window.matchMedia === 'function' &&
      window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    window.scrollTo({ top: 0, behavior: reduceMotion ? 'auto' : 'smooth' });
  }, []);

  const defaultHomeForUser = useMemo(() => {
    if (!currentUser) return 'login';
    if (currentUser.role === 'DOCTOR') return 'doctor-dashboard';
    if (currentUser.role === 'ADMIN') return 'admin-dashboard';
    return 'patient-dashboard';
  }, [currentUser]);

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
      : 'patient';

  const renderScreen = () => {
    if (
      currentUser?.role === 'DOCTOR' &&
      (activeScreen === 'doctor-dashboard' ||
        activeScreen === 'doctor-availability' ||
        activeScreen === 'doctor-pricing' ||
        activeScreen === 'doctor-wallet' ||
        activeScreen === 'appointment-detail')
    ) {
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
          />
        );
      case 'reset-password':
        return <PasswordResetPage onNavigate={navigate} />;
      case 'patient-dashboard':
        return <PatientDashboardPage onNavigate={navigate} />;
      case 'my-schedule':
        return <MySchedulePage onNavigate={navigate} />;
      case 'reminders-list':
        return <RemindersPage role={currentUser?.role} />;
      case 'notifications':
        return <NotificationsPage onNavigate={navigate} />;
      case 'tickets-list':
        return <TicketListPage onNavigate={navigate} />;
      case 'ticket-new':
        return (
          <TicketNewPage
            role={currentUser?.role === 'DOCTOR' ? 'DOCTOR' : 'PATIENT'}
            initialParams={routeParams}
            onNavigate={navigate}
          />
        );
      case 'ticket-detail':
        return <TicketDetailPage ticketId={Number(routeParams.id)} onNavigate={navigate} />;
      case 'doctors-list':
      case 'appointment-booking':
      case 'appointment-summary':
        return (
          <DoctorBookingPage
            initialSpecialtyId={
              routeParams.specialtyId ? Number(routeParams.specialtyId) : undefined
            }
            onNavigate={navigate}
          />
        );
      case 'appointment-detail':
        return currentUser?.role === 'PATIENT' || currentUser?.role === 'DOCTOR' ? (
          <AppointmentDetailPage
            appointmentId={Number(routeParams.id)}
            role={currentUser?.role}
            onNavigate={navigate}
          />
        ) : null;
      case 'doctor-profile':
        return currentUser?.role === 'PATIENT' ? (
          <DoctorProfilePage
            doctorId={Number(routeParams.id)}
            role={currentUser.role}
            onNavigate={navigate}
          />
        ) : null;
      case 'wallet':
        return currentUser?.role === 'PATIENT' || currentUser?.role === 'ELDERLY' ? (
          <WalletPage
            returnAppointmentId={
              routeParams.returnAppointmentId ? Number(routeParams.returnAppointmentId) : undefined
            }
            onNavigate={navigate}
          />
        ) : null;
      case 'doctor-dashboard':
        return <DoctorDashboardPage initialSection="overview" onNavigate={navigate} />;
      case 'doctor-availability':
        return <DoctorDashboardPage initialSection="availability" onNavigate={navigate} />;
      case 'doctor-pricing':
        return currentUser?.role === 'DOCTOR' ? <DoctorPricingPage /> : null;
      case 'doctor-wallet':
        return currentUser?.role === 'DOCTOR' ? <DoctorWalletPage /> : null;
      case 'admin-dashboard':
        return currentUser?.role === 'ADMIN' ? (
          <AdminDashboardPage initialTab="OVERVIEW" onNavigate={navigate} />
        ) : null;
      case 'admin-users':
        return currentUser?.role === 'ADMIN' ? <AdminUsersPage /> : null;
      case 'admin-doctors':
        return currentUser?.role === 'ADMIN' ? (
          <AdminDashboardPage initialTab="DOCTORS" onNavigate={navigate} />
        ) : null;
      case 'admin-reviews':
        return currentUser?.role === 'ADMIN' ? (
          <AdminDashboardPage initialTab="REVIEWS" onNavigate={navigate} />
        ) : null;
      case 'admin-specialties':
        return currentUser?.role === 'ADMIN' ? (
          <AdminDashboardPage initialTab="SPECIALTIES" onNavigate={navigate} />
        ) : null;
      case 'admin-commission':
        return currentUser?.role === 'ADMIN' ? (
          <AdminDashboardPage initialTab="COMMISSION" onNavigate={navigate} />
        ) : null;
      case 'admin-payments':
        return currentUser?.role === 'ADMIN' ? <AdminPaymentsPage /> : null;
      case 'admin-transactions':
        return currentUser?.role === 'ADMIN' ? (
          <AdminTransactionsPage initialParams={routeParams} onNavigate={navigate} />
        ) : null;
      case 'admin-refund-requests':
        return currentUser?.role === 'ADMIN' ? <AdminRefundRequestsPage /> : null;
      case 'admin-finance':
        return currentUser?.role === 'ADMIN' ? <AdminFinancePage /> : null;
      case 'admin-cancellation-policy':
        return currentUser?.role === 'ADMIN' ? <AdminCancellationPolicyPage /> : null;
      case 'admin-scenarios':
        return currentUser?.role === 'ADMIN' ? <AdminScenariosPage /> : null;
      case 'admin-tickets':
        return currentUser?.role === 'ADMIN' ? (
          <AdminTicketListPage initialParams={routeParams} onNavigate={navigate} />
        ) : null;
      case 'admin-ticket-detail':
        return currentUser?.role === 'ADMIN' ? (
          <AdminTicketDetailPage
            ticketId={Number(routeParams.id)}
            initialParams={routeParams}
            onNavigate={navigate}
          />
        ) : null;
      case 'admin-appointments':
        return currentUser?.role === 'ADMIN' ? (
          <AdminAppointmentsPage initialParams={routeParams} onNavigate={navigate} />
        ) : null;
      case 'initial-assessment':
      case 'assessment-result':
        return <AssessmentPage onNavigate={navigate} />;
      case 'assistant':
        return <AssistantPage onNavigate={navigate} />;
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
      case 'api-explorer':
        return <ApiExplorerPage />;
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
        <Box key={activeScreen} className="page-transition" component="main" sx={{ minHeight: '100vh', width: '100%', display: 'grid', alignItems: 'center', p: { xs: 2, sm: 4 } }}>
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
