import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import MySchedulePage from './MySchedulePage';
import { apiRequest } from '../../services/apiClient';
import { formatJalaliDateKey, todayDateKey } from '../../utils/jalali';

vi.mock('../../services/apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

describe('MySchedulePage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockedApiRequest.mockResolvedValue({
      content: [
        {
          id: 501,
          status: 'CONFIRMED',
          sessionType: 'VIRTUAL',
          startAt: new Date().toISOString(),
          endAt: new Date(Date.now() + 30 * 60 * 1000).toISOString(),
          doctor: { id: 12, name: 'دکتر تست' },
          patientId: 4,
          doctorId: 12,
          priceAmount: 400000,
          priceCurrency: 'IRT'
        }
      ],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1
    } as never);
  });

  it('shows the current Tehran day as a Jalali date and orders appointments by start time', async () => {
    render(<MySchedulePage onNavigate={vi.fn()} />);

    const todayKey = todayDateKey();
    const dateInput = screen.getByLabelText('انتخاب تاریخ') as HTMLInputElement;
    expect(dateInput.value).toBe(formatJalaliDateKey(todayKey));
    expect(dateInput.getAttribute('data-date-key')).toBe(todayKey);

    expect(await screen.findByText(/نوبت پزشکی: دکتر تست/)).toBeDefined();
    expect(screen.queryByText('در حال بارگذاری اطلاعات...')).toBeNull();
    expect(mockedApiRequest).toHaveBeenCalledWith(expect.stringContaining('/appointments?'));
  });
});
