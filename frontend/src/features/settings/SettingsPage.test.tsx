import React from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import SettingsPage from './SettingsPage';
import { userService } from '../../services/userService';
import { appointmentService } from '../../services/appointmentService';

const PREFERENCES = {
  fontSize: 'MEDIUM' as const,
  simpleMode: false,
  voiceEnabled: true,
  highContrast: false
};

describe('SettingsPage doctor profile immutability', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('shows a doctor profile as read-only and removes the profile save action', async () => {
    const updateProfile = vi.spyOn(userService, 'updateProfile').mockResolvedValue({
      id: 2,
      email: 'doctor@example.com',
      fullName: 'دکتر مریم احمدی',
      phone: '09121234567',
      role: 'DOCTOR'
    });
    vi.spyOn(userService, 'getProfile').mockResolvedValue({
      id: 2,
      email: 'doctor@example.com',
      fullName: 'دکتر مریم احمدی',
      phone: '09121234567',
      role: 'DOCTOR'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue(PREFERENCES);
    vi.spyOn(appointmentService, 'getDoctorOwnProfile').mockResolvedValue({
      id: 2,
      name: 'دکتر مریم احمدی',
      specialty: { id: 3, name: 'Cardiology' },
      licenseNumber: '123456',
      clinicAddress: 'تهران، خیابان ولیعصر',
      bio: 'متخصص قلب'
    });

    render(<SettingsPage elderlyMode={false} onToggleElderlyMode={vi.fn()} />);

    expect(await screen.findByTestId('doctor-profile-readonly-notice')).toBeDefined();
    expect(screen.queryByRole('button', { name: 'ذخیره مشخصات' })).toBeNull();

    const fullName = screen.getByLabelText('نام و نام خانوادگی') as HTMLInputElement;
    const phone = screen.getByLabelText('شماره تماس') as HTMLInputElement;
    const specialty = screen.getByLabelText('تخصص پزشکی') as HTMLInputElement;
    const license = screen.getByLabelText('شماره نظام پزشکی') as HTMLInputElement;

    expect(fullName.value).toBe('دکتر مریم احمدی');
    expect(phone.value).toBe('09121234567');
    expect(fullName.readOnly).toBe(true);
    expect(phone.readOnly).toBe(true);
    expect(specialty.value).toBe('Cardiology');
    expect(specialty.readOnly).toBe(true);
    expect(license.value).toBe('123456');
    expect(license.readOnly).toBe(true);

    fireEvent.change(fullName, { target: { value: 'نام دیگر' } });
    expect(updateProfile).not.toHaveBeenCalled();
  });

  it('keeps accessibility preferences working for a doctor', async () => {
    const updatePreferences = vi.spyOn(userService, 'updatePreferences').mockResolvedValue({
      ...PREFERENCES,
      highContrast: true
    });
    vi.spyOn(userService, 'getProfile').mockResolvedValue({
      id: 2,
      email: 'doctor@example.com',
      fullName: 'دکتر مریم احمدی',
      phone: '09121234567',
      role: 'DOCTOR'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue(PREFERENCES);
    vi.spyOn(appointmentService, 'getDoctorOwnProfile').mockResolvedValue({
      id: 2,
      name: 'دکتر مریم احمدی'
    });

    render(<SettingsPage elderlyMode={false} onToggleElderlyMode={vi.fn()} />);

    await screen.findByTestId('doctor-profile-readonly-notice');
    fireEvent.click(screen.getByRole('button', { name: 'ذخیره تنظیمات دسترسی‌پذیری' }));

    await waitFor(() => {
      expect(updatePreferences).toHaveBeenCalledTimes(1);
    });
  });

  it('keeps the profile editable for a patient', async () => {
    const updateProfile = vi.spyOn(userService, 'updateProfile').mockResolvedValue({
      id: 10,
      email: 'patient@example.com',
      fullName: 'سارا محمدی',
      phone: '09120000000',
      role: 'PATIENT'
    });
    vi.spyOn(userService, 'getProfile').mockResolvedValue({
      id: 10,
      email: 'patient@example.com',
      fullName: 'سارا محمدی',
      phone: '09120000000',
      role: 'PATIENT'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue(PREFERENCES);
    const getDoctorProfile = vi.spyOn(appointmentService, 'getDoctorOwnProfile');

    render(<SettingsPage elderlyMode={false} onToggleElderlyMode={vi.fn()} />);

    const fullName = (await screen.findByLabelText(/نام و نام خانوادگی/)) as HTMLInputElement;
    expect(fullName.readOnly).toBe(false);
    expect(screen.queryByTestId('doctor-profile-readonly-notice')).toBeNull();
    expect(getDoctorProfile).not.toHaveBeenCalled();

    fireEvent.change(fullName, { target: { value: 'سارا احمدی' } });
    fireEvent.click(screen.getByRole('button', { name: 'ذخیره مشخصات' }));

    await waitFor(() => {
      expect(updateProfile).toHaveBeenCalledWith({ fullName: 'سارا احمدی', phone: '09120000000' });
    });
  });

  it('submits a patient phone without spaces or hyphens', async () => {
    const updateProfile = vi.spyOn(userService, 'updateProfile').mockResolvedValue({
      id: 10,
      email: 'patient@example.com',
      fullName: 'سارا محمدی',
      phone: '09123456789',
      role: 'PATIENT'
    });
    vi.spyOn(userService, 'getProfile').mockResolvedValue({
      id: 10,
      email: 'patient@example.com',
      fullName: 'سارا محمدی',
      phone: '09120000000',
      role: 'PATIENT'
    });
    vi.spyOn(userService, 'getPreferences').mockResolvedValue(PREFERENCES);
    vi.spyOn(appointmentService, 'getDoctorOwnProfile');

    render(<SettingsPage elderlyMode={false} onToggleElderlyMode={vi.fn()} />);

    const phone = (await screen.findByLabelText('شماره تماس')) as HTMLInputElement;
    fireEvent.change(phone, { target: { value: '0912 345-6789' } });
    fireEvent.click(screen.getByRole('button', { name: 'ذخیره مشخصات' }));

    await waitFor(() => {
      expect(updateProfile).toHaveBeenCalledWith({ fullName: 'سارا محمدی', phone: '09123456789' });
    });
  });
});
