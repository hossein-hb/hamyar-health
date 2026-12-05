import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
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
});
