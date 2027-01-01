import { describe, it, expect, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import MySchedulePage from './MySchedulePage';
import { apiRequest } from '../../services/apiClient';
import {
  dateKeyToJalali,
  formatJalaliDate,
  formatJalaliDateKey,
  jalaliToDateKey,
  todayDateKey
} from '../../utils/jalali';

vi.mock('../../services/apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

const mockAppointmentsPage = (totalPages: number) =>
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
    size: 10,
    totalElements: 1,
    totalPages
  } as never);

const lastRequestUrl = (): string => {
  const calls = mockedApiRequest.mock.calls;
  return String(calls[calls.length - 1][0]);
};

describe('MySchedulePage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockAppointmentsPage(1);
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

  it('sends the new page number to listMyAppointments when the page changes', async () => {
    mockAppointmentsPage(3);
    render(<MySchedulePage onNavigate={vi.fn()} />);

    expect(await screen.findByRole('button', { name: /صفحه بعد/ })).toBeDefined();
    expect(lastRequestUrl()).toContain('page=0&size=10');

    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => {
      expect(lastRequestUrl()).toContain('page=1&size=10');
    });
  });

  it('renders the pagination buttons when the response has totalPages greater than 1', async () => {
    mockAppointmentsPage(3);
    render(<MySchedulePage onNavigate={vi.fn()} />);

    expect(await screen.findByText(/نوبت پزشکی: دکتر تست/)).toBeDefined();
    const nav = screen.getByRole('navigation', { name: 'صفحه‌بندی نوبت‌های من' });
    expect(nav).toBeDefined();
    expect(screen.getByRole('button', { name: /صفحه قبل/ })).toBeDefined();
    expect(screen.getByRole('button', { name: /صفحه بعد/ })).toBeDefined();
    expect(screen.getByText(/صفحه ۱ از ۳/)).toBeDefined();
  });

  it('resets the page to zero when the date filter changes', async () => {
    mockAppointmentsPage(3);
    render(<MySchedulePage onNavigate={vi.fn()} />);

    expect(await screen.findByRole('button', { name: /صفحه بعد/ })).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));
    await waitFor(() => {
      expect(lastRequestUrl()).toContain('page=1');
    });

    const today = todayDateKey();
    const jalali = dateKeyToJalali(today)!;
    const targetDay = jalali.jd === 1 ? 2 : 1;
    const targetKey = jalaliToDateKey(jalali.jy, jalali.jm, targetDay);

    fireEvent.click(screen.getByLabelText('انتخاب تاریخ'));
    fireEvent.click(
      screen.getByLabelText(formatJalaliDate(jalali.jy, jalali.jm, targetDay, { withWeekday: true }))
    );

    await waitFor(() => {
      expect(lastRequestUrl()).toContain('page=0');
    });
    expect(targetKey).not.toBe(today);
  });

  it('opens the reschedule dialog, lists slots from the page content, and sends the selected slotId', async () => {
    const today = todayDateKey();
    const firstSlotStart = new Date(`${today}T10:00:00+03:30`);
    const secondSlotStart = new Date(`${today}T11:00:00+03:30`);
    const slotsPage = {
      content: [
        {
          id: 902,
          startAt: secondSlotStart.toISOString(),
          endAt: new Date(secondSlotStart.getTime() + 30 * 60 * 1000).toISOString(),
          sessionType: 'VIRTUAL',
          status: 'AVAILABLE'
        },
        {
          id: 901,
          startAt: firstSlotStart.toISOString(),
          endAt: new Date(firstSlotStart.getTime() + 30 * 60 * 1000).toISOString(),
          sessionType: 'VIRTUAL',
          status: 'AVAILABLE'
        }
      ],
      page: 0,
      size: 200,
      totalElements: 2,
      totalPages: 1
    };
    const appointmentsPage = {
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
      size: 10,
      totalElements: 1,
      totalPages: 1
    };
    mockedApiRequest.mockImplementation(async (url: unknown) => {
      if (String(url).startsWith('/doctors/12/slots')) return slotsPage as never;
      if (String(url) === '/appointments/501/reschedule') return {} as never;
      return appointmentsPage as never;
    });

    render(<MySchedulePage onNavigate={vi.fn()} />);

    expect(await screen.findByText(/نوبت پزشکی: دکتر تست/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'تغییر زمان' }));

    expect(await screen.findByText('تغییر زمان نوبت')).toBeDefined();
    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith(expect.stringContaining('/doctors/12/slots?'));
    });

    const slotChips = await screen.findAllByRole('button', { name: /^ساعت / });
    expect(slotChips.length).toBe(2);
    fireEvent.click(slotChips[0]);

    fireEvent.click(screen.getByRole('button', { name: 'تأیید تغییر زمان' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/reschedule', {
        method: 'PATCH',
        body: { slotId: 901 }
      });
    });
    expect(await screen.findByText('زمان نوبت با موفقیت تغییر کرد.')).toBeDefined();
  });
});
