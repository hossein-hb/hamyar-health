import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import App from './App';
import { authService } from './services/authService';
import { userService } from './services/userService';
import { appointmentService } from './services/appointmentService';
import { notificationService } from './services/notificationService';
import * as apiClient from './services/apiClient';

const adminOnlyRoutes: Array<{ path: string; heading: string; tab?: string }> = [
  { path: '/admin/users', heading: 'مدیریت کاربران' },
  { path: '/admin/doctors', heading: 'پنل مدیریت سامانه', tab: 'مدیریت پزشکان' },
  { path: '/admin/reviews', heading: 'پنل مدیریت سامانه', tab: 'تأیید نظرات' },
  { path: '/admin/specialties', heading: 'پنل مدیریت سامانه', tab: 'تخصص‌های پزشکی' },
  { path: '/admin/commission', heading: 'پنل مدیریت سامانه', tab: 'سیاست کارمزد' },
  { path: '/admin/payments', heading: 'مدیریت پرداخت‌ها' },
  { path: '/admin/transactions', heading: 'مدیریت تراکنش‌ها' },
  { path: '/admin/finance', heading: 'مالی پلتفرم' },
  { path: '/admin/cancellation-policy', heading: 'سیاست لغو و انصراف' },
  { path: '/admin/scenarios', heading: 'سناریوهای ارزیابی علائم' }
];

describe('App role-aware routing, accessibility preferences, and doctor verification guard', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
    authService.setMockMode(false);
    window.history.pushState({}, '', '/');
    vi.spyOn(notificationService, 'list').mockResolvedValue({
      content: [],
      page: 0,
      size: 1,
      totalElements: 0,
      totalPages: 0
    });
  });

  it('keeps unverified PENDING doctor out of doctor-dashboard on direct /doctor navigation', async () => {
    window.history.pushState({}, '', '/doctor');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 2,
      email: 'pending.doctor@hamyar.ir',
      fullName: 'دکتر در انتظار تایید',
      role: 'DOCTOR'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnProfile').mockResolvedValue({
      id: 2,
      name: 'دکتر در انتظار تایید',
      verificationStatus: 'PENDING'
    });

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('حساب پزشک شما در انتظار تأیید است')).toBeDefined();
    });
    expect(screen.queryByText('افزودن ساعت حضور')).toBeNull();
  });

  it('allows VERIFIED doctor to reach doctor-dashboard', async () => {
    window.history.pushState({}, '', '/doctor');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 3,
      email: 'verified.doctor@hamyar.ir',
      fullName: 'دکتر تاییدشده',
      role: 'DOCTOR'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnProfile').mockResolvedValue({
      id: 3,
      name: 'دکتر تاییدشده',
      verificationStatus: 'VERIFIED'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnAppointments').mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 0,
      page: 0,
      size: 20
    });
    vi.spyOn(appointmentService, 'getDoctorOwnSlots').mockResolvedValue({
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0
    });
    vi.spyOn(appointmentService, 'getDoctorAddresses').mockResolvedValue([]);

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('افزودن ساعت حضور')).toBeDefined();
    });
  });

  it('allows VERIFIED doctor to open /doctor/wallet and shows the doctor wallet page', async () => {
    window.history.pushState({}, '', '/doctor/wallet');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 3,
      email: 'verified.doctor@hamyar.ir',
      fullName: 'دکتر تاییدشده',
      role: 'DOCTOR'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnProfile').mockResolvedValue({
      id: 3,
      name: 'دکتر تاییدشده',
      verificationStatus: 'VERIFIED'
    });
    vi.spyOn(apiClient, 'apiRequest').mockImplementation(async (url: unknown) => {
      if (url === '/wallet/doctor') {
        return {
          id: 18,
          doctorId: 3,
          balance: '450000.00',
          outstandingDebt: '0.00',
          currency: 'IRT',
          executionMode: 'SIMULATED'
        } as never;
      }
      if (typeof url === 'string' && url.startsWith('/wallet/doctor/transactions')) {
        return { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } as never;
      }
      return [] as never;
    });

    render(<App />);

    expect(await screen.findByRole('heading', { name: 'کیف پول پزشک' })).toBeDefined();
    expect(await screen.findByTestId('doctor-wallet-balance')).toBeDefined();
    expect(window.location.pathname).toBe('/doctor/wallet');
    expect(screen.queryByRole('button', { name: /شارژ|برداشت/ })).toBeNull();
  });

  it('keeps PATIENT on the standard dashboard when simpleMode is enabled', async () => {
    window.history.pushState({}, '', '/dashboard');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 10,
      email: 'senior@hamyar.ir',
      fullName: 'مادر بزرگوار',
      role: 'PATIENT'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'LARGE',
      simpleMode: true,
      voiceEnabled: true,
      highContrast: false,
    });
    vi.spyOn(apiClient, 'apiRequest').mockResolvedValue([]);
    vi.spyOn(appointmentService, 'listMyAppointments').mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 0,
      page: 0,
      size: 5
    });

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('داشبورد سلامت من')).toBeDefined();
    });
    expect(screen.getByRole('button', { name: 'جستجوی پزشک' })).toBeDefined();
    expect(screen.queryByText(/سالمند/)).toBeNull();
  });

  it('lets ADMIN open /admin/tickets with URL filters and shows the admin ticket menu item', async () => {
    window.history.pushState({}, '', '/admin/tickets?status=OPEN');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 4,
      email: 'admin@hamyar.ir',
      fullName: 'مدیر پشتیبانی',
      role: 'ADMIN'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    const apiSpy = vi.spyOn(apiClient, 'apiRequest').mockImplementation(async (url: unknown) => {
      if (url === '/admin/tickets/stats') {
        return { total: 1, open: 1, inReview: 0, resolved: 0, rejected: 0, unassigned: 1 } as never;
      }
      if (typeof url === 'string' && url.startsWith('/admin/tickets')) {
        return {
          content: [
            {
              id: 71,
              category: 'WALLET_TRANSACTION',
              issueType: 'FAILED_WITHDRAWAL',
              subject: 'برداشت ناموفق',
              status: 'OPEN',
              priority: null,
              createdAt: '2026-12-14T10:00:00Z',
              updatedAt: '2026-12-15T09:00:00Z',
              messageCount: 0,
              requester: { id: 1, displayName: 'سارا محمدی', role: 'PATIENT' },
              assignedTo: null
            }
          ],
          page: 0,
          size: 10,
          totalElements: 1,
          totalPages: 1
        } as never;
      }
      return [] as never;
    });

    render(<App />);

    // The full App render can pass the default 1000 ms wait under CPU load.
    expect(
      await screen.findByRole('heading', { name: 'مدیریت تیکت‌های پشتیبانی' }, { timeout: 3000 })
    ).toBeDefined();
    await waitFor(
      () => {
        expect(screen.getAllByText('برداشت ناموفق').length).toBeGreaterThan(0);
      },
      { timeout: 3000 }
    );
    expect(screen.getAllByText('تیکت‌های پشتیبانی').length).toBeGreaterThan(0);
    expect(apiSpy).toHaveBeenCalledWith(expect.stringContaining('/admin/tickets?status=OPEN'));
  });

  it('loads the admin ticket detail route directly on refresh', async () => {
    window.history.pushState({}, '', '/admin/tickets/71');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 4,
      email: 'admin@hamyar.ir',
      fullName: 'مدیر پشتیبانی',
      role: 'ADMIN'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    vi.spyOn(apiClient, 'apiRequest').mockImplementation(async (url: unknown) => {
      if (url === '/admin/tickets/71') {
        return {
          id: 71,
          category: 'OTHER',
          issueType: 'OTHER',
          subject: 'مشکل ثبت نوبت',
          description: 'مبلغ از حساب کم شد ولی نوبت ثبت نشد.',
          status: 'OPEN',
          priority: null,
          createdAt: '2026-12-14T10:00:00Z',
          updatedAt: '2026-12-15T09:00:00Z',
          messageCount: 0,
          requester: { id: 1, displayName: 'سارا محمدی', role: 'PATIENT' },
          requesterEmail: 'sara@example.com',
          requesterPhone: null,
          assignedTo: null,
          walletTransaction: null,
          doctorFinancialTransaction: null,
          appointment: null,
          resolvedAt: null,
          messages: []
        } as never;
      }
      return [] as never;
    });

    render(<App />);

    expect(await screen.findByText('مشکل ثبت نوبت')).toBeDefined();
    expect(screen.getByRole('button', { name: 'بازگشت به لیست تیکت‌ها' })).toBeDefined();
  });

  it('lets a VERIFIED doctor open /doctor/pricing from navigation', async () => {
    window.history.pushState({}, '', '/doctor/pricing');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 3,
      email: 'verified.doctor@hamyar.ir',
      fullName: 'دکتر تاییدشده',
      role: 'DOCTOR'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnProfile').mockResolvedValue({
      id: 3,
      name: 'دکتر تاییدشده',
      verificationStatus: 'VERIFIED'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnPricing').mockResolvedValue({
      doctorId: 3,
      inPersonFee: 500000,
      virtualFee: null,
      currency: 'IRT',
      minFee: 10000,
      maxFee: 10000000
    });

    render(<App />);

    expect(await screen.findByTestId('current-in-person-fee')).toBeDefined();
    expect(screen.getAllByText('تعرفه‌های ویزیت').length).toBeGreaterThan(0);
    expect(appointmentService.getDoctorOwnPricing).toHaveBeenCalledWith();
  });

  it('redirects a PATIENT away from /doctor/pricing and never calls the pricing API', async () => {
    window.history.pushState({}, '', '/doctor/pricing');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 10,
      email: 'patient@hamyar.ir',
      fullName: 'سارا محمدی',
      role: 'PATIENT'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    vi.spyOn(apiClient, 'apiRequest').mockResolvedValue([] as never);
    vi.spyOn(appointmentService, 'listMyAppointments').mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 0,
      page: 0,
      size: 5
    });
    const pricingSpy = vi.spyOn(appointmentService, 'getDoctorOwnPricing');

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('داشبورد سلامت من')).toBeDefined();
    });
    expect(window.location.pathname).toBe('/dashboard');
    expect(pricingSpy).not.toHaveBeenCalled();
    expect(screen.queryByTestId('current-in-person-fee')).toBeNull();
  });

  it('redirects an unauthenticated user away from /doctor/pricing to login', async () => {
    window.history.pushState({}, '', '/doctor/pricing');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue(null);
    const pricingSpy = vi.spyOn(appointmentService, 'getDoctorOwnPricing');

    render(<App />);

    await waitFor(() => {
      expect(window.location.pathname).toBe('/login');
    });
    expect(pricingSpy).not.toHaveBeenCalled();
    expect(screen.queryByTestId('current-in-person-fee')).toBeNull();
  });

  it('redirects a PATIENT away from /admin/tickets to the patient dashboard', async () => {
    window.history.pushState({}, '', '/admin/tickets');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 10,
      email: 'patient@hamyar.ir',
      fullName: 'سارا محمدی',
      role: 'PATIENT'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    vi.spyOn(apiClient, 'apiRequest').mockResolvedValue([] as never);
    vi.spyOn(appointmentService, 'listMyAppointments').mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 0,
      page: 0,
      size: 5
    });

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('داشبورد سلامت من')).toBeDefined();
    });
    expect(screen.queryByText('مدیریت تیکت‌های پشتیبانی')).toBeNull();
  });

  it('redirects a PATIENT away from /admin/appointments to the patient dashboard without calling the admin API', async () => {
    window.history.pushState({}, '', '/admin/appointments');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 10,
      email: 'patient@hamyar.ir',
      fullName: 'سارا محمدی',
      role: 'PATIENT'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    const apiSpy = vi.spyOn(apiClient, 'apiRequest').mockResolvedValue([] as never);
    vi.spyOn(appointmentService, 'listMyAppointments').mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 0,
      page: 0,
      size: 5
    });

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('داشبورد سلامت من')).toBeDefined();
    });
    expect(window.location.pathname).toBe('/dashboard');
    expect(screen.queryByText('مدیریت نوبت‌ها')).toBeNull();
    expect(
      apiSpy.mock.calls.some(([url]) => String(url).startsWith('/admin/appointments'))
    ).toBe(false);
  });

  it('lets a PATIENT open /appointments/501 directly and loads the pending-payment detail', async () => {
    window.history.pushState({}, '', '/appointments/501');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 10,
      email: 'patient@hamyar.ir',
      fullName: 'سارا محمدی',
      role: 'PATIENT'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    vi.spyOn(apiClient, 'apiRequest').mockImplementation(async (url: unknown) => {
      if (url === '/appointments/501') {
        return {
          id: 501,
          status: 'PENDING_PAYMENT',
          sessionType: 'VIRTUAL',
          doctor: { id: 12, name: 'دکتر مریم احمدی', specialty: { id: 3, name: 'قلب' } },
          startAt: '2026-12-17T09:00:00Z',
          endAt: '2026-12-17T09:30:00Z',
          priceAmount: 400000,
          priceCurrency: 'IRT',
          paymentExpiresAt: new Date(Date.now() + 15 * 60 * 1000).toISOString(),
          reminderIds: [],
          assessmentShared: false
        } as never;
      }
      if (url === '/wallet') {
        return { id: 1, balance: '500000.00', currency: 'IRT' } as never;
      }
      if (typeof url === 'string' && url.startsWith('/wallet/transactions')) {
        return { content: [], page: 0, size: 5, totalElements: 0, totalPages: 0 } as never;
      }
      return [] as never;
    });

    render(<App />);

    expect(await screen.findByText('جزئیات نوبت')).toBeDefined();
    expect(window.location.pathname).toBe('/appointments/501');
    expect(await screen.findByTestId('appointment-status')).toBeDefined();
    expect(screen.getByText('در انتظار پرداخت')).toBeDefined();
  });

  it('opens the wallet route with return context and returns to the appointment', async () => {
    window.history.pushState({}, '', '/wallet?returnAppointmentId=501');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 10,
      email: 'patient@hamyar.ir',
      fullName: 'سارا محمدی',
      role: 'PATIENT'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    vi.spyOn(apiClient, 'apiRequest').mockImplementation(async (url: unknown) => {
      if (url === '/wallet') {
        return { id: 1, balance: '500000.00', currency: 'IRT' } as never;
      }
      if (typeof url === 'string' && url.startsWith('/wallet/transactions')) {
        return { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } as never;
      }
      if (url === '/appointments/501') {
        return {
          id: 501,
          status: 'PENDING_PAYMENT',
          sessionType: 'VIRTUAL',
          doctor: { id: 12, name: 'دکتر مریم احمدی', specialty: { id: 3, name: 'قلب' } },
          startAt: '2026-12-17T09:00:00Z',
          endAt: '2026-12-17T09:30:00Z',
          priceAmount: 400000,
          priceCurrency: 'IRT',
          paymentExpiresAt: new Date(Date.now() + 15 * 60 * 1000).toISOString(),
          reminderIds: [],
          assessmentShared: false
        } as never;
      }
      return [] as never;
    });

    render(<App />);

    expect(await screen.findByText('کیف پول من')).toBeDefined();
    expect(window.location.pathname).toBe('/wallet');
    expect(await screen.findByText(/نوبت شماره ۵۰۱/)).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: /بازگشت به نوبت/ }));

    expect(await screen.findByText('جزئیات نوبت')).toBeDefined();
    await waitFor(() => {
      expect(window.location.pathname).toBe('/appointments/501');
    });
  });

  it('lets a PATIENT open /doctors/12 and loads the doctor profile with its reviews', async () => {
    window.history.pushState({}, '', '/doctors/12');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 10,
      email: 'patient@hamyar.ir',
      fullName: 'سارا محمدی',
      role: 'PATIENT'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    const profileSpy = vi.spyOn(appointmentService, 'getDoctorProfile').mockResolvedValue({
      id: 12,
      name: 'دکتر مریم احمدی',
      specialty: { id: 3, name: 'قلب' },
      ratingAverage: null,
      ratingCount: null
    });
    const reviewsSpy = vi.spyOn(appointmentService, 'listDoctorReviews').mockResolvedValue({
      content: [],
      page: 0,
      size: 5,
      totalElements: 0,
      totalPages: 0
    });
    const appointmentsSpy = vi
      .spyOn(appointmentService, 'listMyAppointments')
      .mockResolvedValue({
        content: [
          {
            id: 501,
            doctor: { id: 12, name: 'دکتر مریم احمدی', specialty: { id: 3, name: 'قلب' } },
            startAt: '2026-12-01T09:00:00Z',
            endAt: '2026-12-01T09:30:00Z',
            sessionType: 'VIRTUAL',
            status: 'COMPLETED'
          }
        ],
        page: 0,
        size: 100,
        totalElements: 1,
        totalPages: 1
      });

    render(<App />);

    expect((await screen.findByTestId('doctor-profile-name')).textContent).toBe(
      'دکتر مریم احمدی'
    );
    expect(window.location.pathname).toBe('/doctors/12');
    expect(screen.getByTestId('review-form')).toBeDefined();
    expect(profileSpy).toHaveBeenCalledWith(12);
    expect(reviewsSpy).toHaveBeenCalledWith(12, { page: 0, size: 5 });
    expect(appointmentsSpy).toHaveBeenCalledWith({
      status: 'COMPLETED',
      page: 0,
      size: 100
    });
  });

  it('redirects DOCTOR away from /doctors/12 without loading the profile or review flow', async () => {
    window.history.pushState({}, '', '/doctors/12');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 3,
      email: 'verified.doctor@hamyar.ir',
      fullName: 'دکتر تاییدشده',
      role: 'DOCTOR'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnProfile').mockResolvedValue({
      id: 3,
      name: 'دکتر تاییدشده',
      verificationStatus: 'VERIFIED'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnAppointments').mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 0,
      page: 0,
      size: 20
    });
    vi.spyOn(appointmentService, 'getDoctorOwnSlots').mockResolvedValue({
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0
    });
    vi.spyOn(apiClient, 'apiRequest').mockResolvedValue([] as never);
    const profileSpy = vi.spyOn(appointmentService, 'getDoctorProfile');
    const createReviewSpy = vi.spyOn(appointmentService, 'createReview');

    render(<App />);

    await waitFor(() => {
      expect(window.location.pathname).toBe('/doctor');
    });
    expect(profileSpy).not.toHaveBeenCalled();
    expect(createReviewSpy).not.toHaveBeenCalled();
    expect(screen.queryByTestId('review-form')).toBeNull();
  });

  it('redirects ADMIN away from /doctors/12 without loading the profile or review flow', async () => {
    window.history.pushState({}, '', '/doctors/12');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 4,
      email: 'admin@hamyar.ir',
      fullName: 'مدیر پشتیبانی',
      role: 'ADMIN'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    vi.spyOn(apiClient, 'apiRequest').mockResolvedValue({} as never);
    const profileSpy = vi.spyOn(appointmentService, 'getDoctorProfile');
    const createReviewSpy = vi.spyOn(appointmentService, 'createReview');

    render(<App />);

    await waitFor(() => {
      expect(window.location.pathname).toBe('/admin');
    });
    expect(profileSpy).not.toHaveBeenCalled();
    expect(createReviewSpy).not.toHaveBeenCalled();
    expect(screen.queryByTestId('review-form')).toBeNull();
  });

  it('redirects an unauthenticated user away from /doctors/12 to login', async () => {
    window.history.pushState({}, '', '/doctors/12');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue(null);
    const profileSpy = vi.spyOn(appointmentService, 'getDoctorProfile');

    render(<App />);

    await waitFor(() => {
      expect(window.location.pathname).toBe('/login');
    });
    expect(profileSpy).not.toHaveBeenCalled();
    expect(screen.queryByTestId('review-form')).toBeNull();
  });

  it('redirects DOCTOR away from /wallet without calling the patient wallet API', async () => {
    window.history.pushState({}, '', '/wallet');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 3,
      email: 'verified.doctor@hamyar.ir',
      fullName: 'دکتر تاییدشده',
      role: 'DOCTOR'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnProfile').mockResolvedValue({
      id: 3,
      name: 'دکتر تاییدشده',
      verificationStatus: 'VERIFIED'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnAppointments').mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 0,
      page: 0,
      size: 20
    });
    vi.spyOn(appointmentService, 'getDoctorOwnSlots').mockResolvedValue({
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0
    });
    const apiSpy = vi.spyOn(apiClient, 'apiRequest').mockResolvedValue([] as never);

    render(<App />);

    await waitFor(() => {
      expect(window.location.pathname).toBe('/doctor');
    });
    expect(apiSpy.mock.calls.some(([url]) => url === '/wallet')).toBe(false);
    expect(screen.queryByText('کیف پول من')).toBeNull();
  });

  it('allows a VERIFIED doctor to open /appointments/501 without calling the patient wallet API', async () => {
    window.history.pushState({}, '', '/appointments/501');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 3,
      email: 'verified.doctor@hamyar.ir',
      fullName: 'دکتر تاییدشده',
      role: 'DOCTOR'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnProfile').mockResolvedValue({
      id: 3,
      name: 'دکتر تاییدشده',
      verificationStatus: 'VERIFIED'
    });
    const apiSpy = vi.spyOn(apiClient, 'apiRequest').mockImplementation(async (url: unknown) => {
      if (url === '/appointments/501') {
        return {
          id: 501,
          status: 'CONFIRMED',
          sessionType: 'VIRTUAL',
          doctor: { id: 3, name: 'دکتر تاییدشده', specialty: { id: 3, name: 'قلب' } },
          patient: { id: 42, name: 'سارا محمدی' },
          startAt: '2026-12-17T09:00:00Z',
          endAt: '2026-12-17T09:30:00Z',
          reason: 'درد زانو',
          priceAmount: 400000,
          priceCurrency: 'IRT',
          payment: { status: 'APPROVED', amount: 400000, currency: 'IRT', paidAt: '2026-12-17T08:05:00Z' },
          reminderIds: [],
          assessmentShared: false
        } as never;
      }
      if (url === '/appointments/501/session') {
        return {
          sessionType: 'VIRTUAL',
          joinUrl: 'https://meet.example.test/room-501',
          startAt: '2026-12-17T09:00:00Z',
          endAt: '2026-12-17T09:30:00Z',
          status: 'CONFIRMED'
        } as never;
      }
      return [] as never;
    });

    render(<App />);

    expect((await screen.findByTestId('detail-patient-name')).textContent).toContain('سارا محمدی');
    expect(window.location.pathname).toBe('/appointments/501');
    expect(apiSpy.mock.calls.some(([url]) => url === '/wallet')).toBe(false);
    expect(screen.queryByTestId('wallet-balance')).toBeNull();
  });

  it('keeps a REJECTED doctor out of appointment-detail on direct navigation', async () => {
    window.history.pushState({}, '', '/appointments/501');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 4,
      email: 'rejected.doctor@hamyar.ir',
      fullName: 'دکتر ردشده',
      role: 'DOCTOR'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnProfile').mockResolvedValue({
      id: 4,
      name: 'دکتر ردشده',
      verificationStatus: 'REJECTED'
    });
    const apiSpy = vi.spyOn(apiClient, 'apiRequest').mockResolvedValue([] as never);

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('حساب پزشک شما تأیید نشد')).toBeDefined();
    });
    expect(screen.queryByTestId('detail-patient-name')).toBeNull();
    expect(
      apiSpy.mock.calls.some(([url]) => String(url).startsWith('/appointments/501'))
    ).toBe(false);
  });

  it('lets ADMIN open /admin/appointments with URL filters and shows the appointments menu item', async () => {
    window.history.pushState({}, '', '/admin/appointments?status=CONFIRMED');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 4,
      email: 'admin@hamyar.ir',
      fullName: 'مدیر پشتیبانی',
      role: 'ADMIN'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    const apiSpy = vi.spyOn(apiClient, 'apiRequest').mockImplementation(async (url: unknown) => {
      if (typeof url === 'string' && url.startsWith('/admin/appointments')) {
        return {
          content: [
            {
              id: 501,
              status: 'CONFIRMED',
              sessionType: 'VIRTUAL',
              doctor: { id: 12, name: 'دکتر مریم احمدی', specialty: { id: 3, name: 'قلب' } },
              patient: { id: 41, name: 'سارا محمدی' },
              startAt: '2026-12-17T09:00:00Z',
              endAt: '2026-12-17T09:30:00Z',
              priceAmount: 400000,
              priceCurrency: 'IRT',
              paymentExpiresAt: null
            }
          ],
          page: 0,
          size: 10,
          totalElements: 1,
          totalPages: 1
        } as never;
      }
      return [] as never;
    });

    render(<App />);

    expect(await screen.findByText('مدیریت نوبت‌ها')).toBeDefined();
    await waitFor(() => {
      expect(screen.getAllByText(/دکتر مریم احمدی/).length).toBeGreaterThan(0);
    });
    expect(screen.getAllByText('نوبت‌ها').length).toBeGreaterThan(0);
    expect(apiSpy).toHaveBeenCalledWith(
      expect.stringContaining('/admin/appointments?status=CONFIRMED&page=0&size=10')
    );
  });

  it('lets ADMIN open /admin and see the admin dashboard', async () => {
    window.history.pushState({}, '', '/admin');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 4,
      email: 'admin@hamyar.ir',
      fullName: 'مدیر پشتیبانی',
      role: 'ADMIN'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    vi.spyOn(apiClient, 'apiRequest').mockImplementation(async (url: unknown) => {
      if (typeof url === 'string' && url.startsWith('/admin/commission-policy')) {
        return { id: 1, rate: 10 } as never;
      }
      return [] as never;
    });

    render(<App />);

    expect(await screen.findByText('پنل مدیریت سامانه')).toBeDefined();
    expect(window.location.pathname).toBe('/admin');
  });

  it('redirects a PATIENT away from /admin to the patient dashboard without calling the admin API', async () => {
    window.history.pushState({}, '', '/admin');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 10,
      email: 'patient@hamyar.ir',
      fullName: 'سارا محمدی',
      role: 'PATIENT'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    const apiSpy = vi.spyOn(apiClient, 'apiRequest').mockResolvedValue([] as never);
    vi.spyOn(appointmentService, 'listMyAppointments').mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 0,
      page: 0,
      size: 5
    });

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('داشبورد سلامت من')).toBeDefined();
    });
    expect(window.location.pathname).toBe('/dashboard');
    expect(screen.queryByText('پنل مدیریت سامانه')).toBeNull();
    expect(apiSpy.mock.calls.some(([url]) => String(url).startsWith('/admin'))).toBe(false);
  });

  it('redirects a DOCTOR away from /admin/tickets/71 without calling the admin ticket API', async () => {
    window.history.pushState({}, '', '/admin/tickets/71');

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 3,
      email: 'verified.doctor@hamyar.ir',
      fullName: 'دکتر تاییدشده',
      role: 'DOCTOR'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnProfile').mockResolvedValue({
      id: 3,
      name: 'دکتر تاییدشده',
      verificationStatus: 'VERIFIED'
    });
    vi.spyOn(appointmentService, 'getDoctorOwnAppointments').mockResolvedValue({
      content: [],
      totalElements: 0,
      totalPages: 0,
      page: 0,
      size: 20
    });
    vi.spyOn(appointmentService, 'getDoctorOwnSlots').mockResolvedValue({
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0
    });
    const apiSpy = vi.spyOn(apiClient, 'apiRequest').mockResolvedValue([] as never);

    render(<App />);

    await waitFor(() => {
      expect(window.location.pathname).toBe('/doctor');
    });
    expect(screen.getByText('افزودن ساعت حضور')).toBeDefined();
    expect(screen.queryByText('بازگشت به لیست تیکت‌ها')).toBeNull();
    expect(
      apiSpy.mock.calls.some(([url]) => String(url).startsWith('/admin/tickets'))
    ).toBe(false);
  });

  it.each(adminOnlyRoutes)('lets ADMIN open $path', async ({ path, heading, tab }) => {
    window.history.pushState({}, '', path);

    vi.spyOn(authService, 'restoreSession').mockResolvedValue();
    vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
      id: 4,
      email: 'admin@hamyar.ir',
      fullName: 'مدیر پشتیبانی',
      role: 'ADMIN'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue({
      fontSize: 'MEDIUM',
      simpleMode: false,
      voiceEnabled: true,
      highContrast: false
    });
    vi.spyOn(apiClient, 'apiRequest').mockImplementation(async (url: unknown) => {
      if (typeof url === 'string' && url.startsWith('/financial/admin/commission-policy')) {
        return null as never;
      }
      return [] as never;
    });

    render(<App />);

    expect((await screen.findAllByText(heading)).length).toBeGreaterThan(0);
    if (tab) {
      expect(screen.getByRole('tab', { name: tab, selected: true })).toBeDefined();
    }
    expect(window.location.pathname).toBe(path);
  });

  it.each(adminOnlyRoutes)(
    'redirects a PATIENT away from $path to the patient dashboard without calling the admin API',
    async ({ path }) => {
      window.history.pushState({}, '', path);

      vi.spyOn(authService, 'restoreSession').mockResolvedValue();
      vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
        id: 10,
        email: 'patient@hamyar.ir',
        fullName: 'سارا محمدی',
        role: 'PATIENT'
      });
      vi.spyOn(userService, 'getPreferences').mockResolvedValue({
        fontSize: 'MEDIUM',
        simpleMode: false,
        voiceEnabled: true,
        highContrast: false
      });
      const apiSpy = vi.spyOn(apiClient, 'apiRequest').mockResolvedValue([] as never);
      vi.spyOn(appointmentService, 'listMyAppointments').mockResolvedValue({
        content: [],
        totalElements: 0,
        totalPages: 0,
        page: 0,
        size: 5
      });

      render(<App />);

      await waitFor(() => {
        expect(screen.getByText('داشبورد سلامت من')).toBeDefined();
      });
      expect(window.location.pathname).toBe('/dashboard');
      expect(apiSpy.mock.calls.some(([url]) => String(url).startsWith('/admin'))).toBe(false);
    }
  );
});
