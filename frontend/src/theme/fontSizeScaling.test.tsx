import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import App from '../App';
import { authService } from '../services/authService';
import { userService, UserPreferences } from '../services/userService';
import { appointmentService } from '../services/appointmentService';
import * as apiClient from '../services/apiClient';

function mockAuthenticatedPatient(initialPrefs: UserPreferences) {
  let savedPrefs = { ...initialPrefs };
  vi.spyOn(authService, 'restoreSession').mockResolvedValue();
  vi.spyOn(authService, 'getCurrentUser').mockReturnValue({
    id: 1,
    email: 'patient@hamyar.ir',
    fullName: 'احمد رضایی',
    role: 'PATIENT'
  });
  vi.spyOn(userService, 'getProfile').mockResolvedValue({
    id: 1,
    email: 'patient@hamyar.ir',
    fullName: 'احمد رضایی',
    phone: '09121234567',
    role: 'PATIENT'
  });
  vi.spyOn(userService, 'getPreferences').mockImplementation(async () => ({ ...savedPrefs }));
  vi.spyOn(userService, 'updatePreferences').mockImplementation(async (next) => {
    savedPrefs = { ...next };
    return { ...savedPrefs };
  });
  vi.spyOn(apiClient, 'apiRequest').mockResolvedValue([]);
  vi.spyOn(appointmentService, 'listMyAppointments').mockResolvedValue({
    content: [],
    totalElements: 0,
    totalPages: 0,
    number: 0,
    size: 5
  });
}

describe('Font size preference scaling across UI', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
    authService.setMockMode(false);
    window.history.pushState({}, '', '/dashboard');
  });

  it('scales dashboard text, buttons, and navigation across SMALL, MEDIUM, and LARGE', async () => {
    const readPx = (el: Element | null) =>
      el ? parseFloat(getComputedStyle(el).fontSize) : NaN;

    const results: Record<string, Record<string, number>> = {};

    for (const size of ['SMALL', 'MEDIUM', 'LARGE'] as const) {
      vi.restoreAllMocks();
      window.history.pushState({}, '', '/dashboard');
      mockAuthenticatedPatient({
        fontSize: size,
        simpleMode: false,
        voiceEnabled: true,
        highContrast: false,
      });

      const { unmount } = render(<App />);

      await waitFor(() => {
        expect(screen.getByText('داشبورد سلامت من')).toBeDefined();
        expect(document.querySelector(`.hamyar-font-${size.toLowerCase()}`)).not.toBeNull();
      });

      const dashHeading = screen.getByRole('heading', { name: 'داشبورد سلامت من' });
      const dashBody = screen.getByText('مدیریت نوبت‌های پزشکی و دسترسی به خدمات سلامت');
      const dashButton = screen.getByRole('button', { name: 'جستجوی پزشک' });
      const navItem = screen.getByText('تنظیمات حساب');

      results[size] = {
        dashHeading: readPx(dashHeading),
        dashBody: readPx(dashBody),
        dashButton: readPx(dashButton),
        navItem: readPx(navItem)
      };

      unmount();
    }

    console.log('FONT_SIZE_METRICS:', JSON.stringify(results));

    expect(results.SMALL.dashHeading).toBeLessThan(results.MEDIUM.dashHeading);
    expect(results.MEDIUM.dashHeading).toBeLessThan(results.LARGE.dashHeading);

    expect(results.SMALL.dashBody).toBeLessThan(results.MEDIUM.dashBody);
    expect(results.MEDIUM.dashBody).toBeLessThan(results.LARGE.dashBody);

    expect(results.SMALL.dashButton).toBeLessThan(results.MEDIUM.dashButton);
    expect(results.MEDIUM.dashButton).toBeLessThan(results.LARGE.dashButton);

    expect(results.SMALL.navItem).toBeLessThan(results.MEDIUM.navItem);
    expect(results.MEDIUM.navItem).toBeLessThan(results.LARGE.navItem);


  });

  it('persists font size via PUT /users/me/preferences from Settings and keeps it independent of simpleMode', async () => {
    window.history.pushState({}, '', '/settings');
    mockAuthenticatedPatient({
      fontSize: 'MEDIUM',
      simpleMode: true,
      voiceEnabled: true,
      highContrast: false,
    });

    render(<App />);

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'تنظیمات حساب کاربری' })).toBeDefined();
    });

    const headingBefore = parseFloat(
      getComputedStyle(screen.getByRole('heading', { name: 'تنظیمات حساب کاربری' })).fontSize
    );

    // Change MUI Select for fontSize to LARGE (wait for the profile/preferences load to finish)
    const fontSelect = await screen.findByRole('combobox');
    fireEvent.mouseDown(fontSelect);
    const largeOption = await screen.findByRole('option', { name: 'بزرگ' });
    fireEvent.click(largeOption);

    fireEvent.click(screen.getByRole('button', { name: 'ذخیره تنظیمات دسترسی‌پذیری' }));

    await waitFor(() => {
      expect(userService.updatePreferences).toHaveBeenCalledWith(
        expect.objectContaining({
          fontSize: 'LARGE',
          simpleMode: true
        })
      );
    });

    const headingAfter = parseFloat(
      getComputedStyle(screen.getByRole('heading', { name: 'تنظیمات حساب کاربری' })).fontSize
    );
    expect(headingAfter).toBeGreaterThan(headingBefore);
  });
});
