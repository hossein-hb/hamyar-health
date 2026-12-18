import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import DoctorDashboardPage from './DoctorDashboardPage';
import { appointmentService } from '../../services/appointmentService';

describe('DoctorDashboardPage', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(appointmentService, 'getDoctorOwnAppointments').mockResolvedValue({
      content: [
        {
          id: 501,
          status: 'CONFIRMED',
          sessionType: 'VIRTUAL',
          startAt: '2026-12-17T09:00:00.000Z',
          endAt: '2026-12-17T09:30:00.000Z',
          patient: { id: 42, name: 'سارا محمدی' }
        }
      ],
      totalElements: 1,
      totalPages: 1,
      page: 0,
      size: 20
    });
    vi.spyOn(appointmentService, 'getDoctorOwnSlots').mockResolvedValue([]);
  });

  afterEach(() => {
    cleanup();
  });

  it('opens appointment details from a doctor appointment row', async () => {
    const onNavigate = vi.fn();
    render(<DoctorDashboardPage onNavigate={onNavigate} />);

    expect(await screen.findByText('سارا محمدی')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'جزئیات' }));

    expect(onNavigate).toHaveBeenCalledWith('appointment-detail', { id: 501 });
  });

  it('does not render a detail action without a navigation handler', async () => {
    render(<DoctorDashboardPage />);

    expect(await screen.findByText('سارا محمدی')).toBeDefined();
    expect(screen.queryByRole('button', { name: 'جزئیات' })).toBeNull();
  });
});
