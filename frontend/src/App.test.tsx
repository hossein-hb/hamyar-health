import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import App from './App';
import { authService } from './services/authService';
import { userService } from './services/userService';
import { appointmentService } from './services/appointmentService';
import * as apiClient from './services/apiClient';

describe('App role-aware routing, accessibility preferences, and doctor verification guard', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
    authService.setMockMode(false);
    window.history.pushState({}, '', '/');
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
      number: 0,
      size: 20
    });
    vi.spyOn(appointmentService, 'getDoctorOwnSlots').mockResolvedValue([]);

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('افزودن ساعت حضور')).toBeDefined();
    });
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
      number: 0,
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

    expect(await screen.findByText('مدیریت تیکت‌های پشتیبانی')).toBeDefined();
    await waitFor(() => {
      expect(screen.getAllByText('برداشت ناموفق').length).toBeGreaterThan(0);
    });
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
      number: 0,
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
      number: 0,
      size: 5
    });

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('داشبورد سلامت من')).toBeDefined();
    });
    expect(screen.queryByText('مدیریت تیکت‌های پشتیبانی')).toBeNull();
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
      number: 0,
      size: 20
    });
    vi.spyOn(appointmentService, 'getDoctorOwnSlots').mockResolvedValue([]);
    const apiSpy = vi.spyOn(apiClient, 'apiRequest').mockResolvedValue([] as never);

    render(<App />);

    await waitFor(() => {
      expect(window.location.pathname).toBe('/doctor');
    });
    expect(apiSpy.mock.calls.some(([url]) => url === '/wallet')).toBe(false);
    expect(screen.queryByText('کیف پول من')).toBeNull();
  });
});
