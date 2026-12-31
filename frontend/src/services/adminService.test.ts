import { describe, it, expect, vi, beforeEach } from 'vitest';
import { apiRequest } from './apiClient';
import { adminService } from './adminService';

vi.mock('./apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

describe('adminService appointments', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
    mockedApiRequest.mockResolvedValue({} as never);
  });

  it('builds the admin appointments query with repeated status, window, ids and page', async () => {
    await adminService.listAppointments({
      status: ['CONFIRMED', 'CANCELLED'],
      from: '2026-11-01T00:00:00Z',
      to: '2026-12-01T00:00:00Z',
      patientId: 4,
      doctorId: 12,
      page: 1,
      size: 10
    });

    expect(mockedApiRequest).toHaveBeenCalledWith(
      '/admin/appointments?status=CONFIRMED&status=CANCELLED&from=2026-11-01T00%3A00%3A00Z&to=2026-12-01T00%3A00%3A00Z&patientId=4&doctorId=12&page=1&size=10'
    );
  });

  it('omits undefined filters and returns the page response', async () => {
    const page = { content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 };
    mockedApiRequest.mockResolvedValue(page as never);

    const result = await adminService.listAppointments();

    expect(mockedApiRequest).toHaveBeenCalledWith('/admin/appointments');
    expect(result).toEqual(page);
  });

  it('sends an admin cancellation with an optional reason', async () => {
    await adminService.cancelAppointmentAsAdmin(501, 'پزشک در دسترس نیست');
    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/admin/501/cancel', {
      method: 'PATCH',
      body: { reason: 'پزشک در دسترس نیست' }
    });

    mockedApiRequest.mockClear();
    await adminService.cancelAppointmentAsAdmin(502);
    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/admin/502/cancel', {
      method: 'PATCH',
      body: undefined
    });
  });

  it('sends the mandatory emergency exemption reason', async () => {
    await adminService.approveEmergencyExemption(501, 'لغو اضطراری پزشک');
    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/admin/501/emergency-exemption', {
      method: 'PATCH',
      body: { reason: 'لغو اضطراری پزشک' }
    });
  });
});
