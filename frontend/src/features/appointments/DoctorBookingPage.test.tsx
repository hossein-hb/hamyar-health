import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import DoctorBookingPage from './DoctorBookingPage';
import { apiRequest } from '../../services/apiClient';

vi.mock('../../services/apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

const at = (hour: number, minute = 0) => {
  const date = new Date();
  date.setHours(hour, minute, 0, 0);
  return date.toISOString();
};

const slot = (
  id: number,
  hour: number,
  status: 'AVAILABLE' | 'BOOKED' | 'UNAVAILABLE' | 'PAST',
  extra: Record<string, unknown> = {}
) => ({
  id,
  startAt: at(hour),
  endAt: at(hour, 30),
  sessionType: 'VIRTUAL',
  status,
  isBookable: status === 'AVAILABLE',
  ...extra
});

const freeSlot = slot(1, 9, 'AVAILABLE');
const bookedSlot = slot(2, 10, 'BOOKED');
const pastSlot = slot(3, 8, 'PAST');
const closedSlot = slot(4, 11, 'UNAVAILABLE');

const doctorWithSlot = {
  id: 12,
  name: 'دکتر مریم احمدی',
  specialty: { id: 3, name: 'قلب' },
  firstAvailableSlot: freeSlot.startAt
};

const doctorWithoutSlot = {
  id: 13,
  name: 'دکتر رضا کریمی',
  specialty: { id: 4, name: 'پوست' },
  firstAvailableSlot: null
};

/** Answers the specialties, the doctor page and both slot requests (window and single day). */
function mockBackend(options: { doctors?: unknown[]; windowSlots?: unknown[]; daySlots?: unknown[] } = {}) {
  mockedApiRequest.mockImplementation(async (url: string) => {
    if (url === '/specialties') return [] as never;
    if (url === '/doctors') {
      return { content: options.doctors ?? [doctorWithSlot, doctorWithoutSlot] } as never;
    }
    if (url.includes('/slots')) {
      const query = new URLSearchParams(url.split('?')[1] ?? '');
      const windowRequest = query.get('from') !== query.get('to');
      const slots = windowRequest
        ? options.windowSlots ?? options.daySlots ?? []
        : options.daySlots ?? [];
      return slots as never;
    }
    if (url === '/appointments') {
      return { id: 501, status: 'CONFIRMED' } as never;
    }
    return {} as never;
  });
}

async function openBookingDialog() {
  render(<DoctorBookingPage />);
  const buttons = await screen.findAllByRole('button', { name: /مشاهده زمان‌ها و رزرو/ });
  fireEvent.click(buttons[0]);
  await screen.findAllByTestId('slot-chip');
}

function slotChip(status: string) {
  return screen.getAllByTestId('slot-chip').find((chip) => chip.dataset.status === status);
}

describe('DoctorBookingPage slots', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
  });

  it('shows the first bookable window and the no-availability message per doctor', async () => {
    mockBackend({ daySlots: [freeSlot] });
    render(<DoctorBookingPage />);

    expect(await screen.findByText(/اولین نوبت آزاد:/)).toBeDefined();
    expect(screen.getByText('در حال حاضر نوبت آزادی وجود ندارد.')).toBeDefined();
  });

  it('lets a free slot be selected and books it', async () => {
    mockBackend({ daySlots: [freeSlot, bookedSlot] });
    await openBookingDialog();

    const confirm = screen.getByRole('button', { name: 'تأیید و رزرو نوبت' });
    expect((confirm as HTMLButtonElement).disabled).toBe(true);

    fireEvent.click(slotChip('AVAILABLE')!);

    await waitFor(() => expect(slotChip('AVAILABLE')?.dataset.selected).toBe('true'));
    expect((screen.getByRole('button', { name: 'تأیید و رزرو نوبت' }) as HTMLButtonElement).disabled).toBe(false);

    fireEvent.click(screen.getByRole('button', { name: 'تأیید و رزرو نوبت' }));
    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments', {
        method: 'POST',
        body: expect.objectContaining({ doctorId: 12, slotId: 1 })
      });
    });
  });

  it('keeps booked, closed and past slots out of reach', async () => {
    mockBackend({ daySlots: [freeSlot, bookedSlot, pastSlot, closedSlot] });
    await openBookingDialog();

    for (const status of ['BOOKED', 'PAST', 'UNAVAILABLE']) {
      fireEvent.click(slotChip(status)!);
    }

    expect(slotChip('BOOKED')?.dataset.selected).toBe('false');
    expect(slotChip('PAST')?.dataset.selected).toBe('false');
    expect(slotChip('UNAVAILABLE')?.dataset.selected).toBe('false');
    expect((screen.getByRole('button', { name: 'تأیید و رزرو نوبت' }) as HTMLButtonElement).disabled).toBe(true);
  });

  it('says so when the doctor has no window at all', async () => {
    mockBackend({ windowSlots: [], daySlots: [] });
    render(<DoctorBookingPage />);
    fireEvent.click((await screen.findAllByRole('button', { name: /مشاهده زمان‌ها و رزرو/ }))[0]);

    expect(await screen.findByText('در حال حاضر نوبت آزادی وجود ندارد.')).toBeDefined();
    expect(screen.queryAllByTestId('slot-chip')).toHaveLength(0);
  });

  it('reports the conflict and reloads the day when the slot was taken meanwhile', async () => {
    mockBackend({ daySlots: [freeSlot] });
    await openBookingDialog();

    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/appointments') return Promise.reject({ status: 409, message: 'این بازه قبلاً رزرو شده است' });
      if (url.includes('/slots')) return [bookedSlot] as never;
      return {} as never;
    });

    fireEvent.click(slotChip('AVAILABLE')!);
    await waitFor(() => expect(slotChip('AVAILABLE')?.dataset.selected).toBe('true'));
    fireEvent.click(screen.getByRole('button', { name: 'تأیید و رزرو نوبت' }));

    expect(await screen.findByText('این بازه قبلاً رزرو شده است')).toBeDefined();
    await waitFor(() => expect(slotChip('BOOKED')).toBeDefined());
    expect(slotChip('AVAILABLE')).toBeUndefined();
    expect(screen.getByText(/همه زمان‌های این روز رزرو شده/)).toBeDefined();
  });

  it('reloads the day after picking another date', async () => {
    const tomorrow = new Date();
    tomorrow.setDate(tomorrow.getDate() + 1);
    tomorrow.setHours(9, 0, 0, 0);
    const tomorrowSlot = { ...freeSlot, id: 9, startAt: tomorrow.toISOString(), endAt: tomorrow.toISOString() };
    mockBackend({ windowSlots: [freeSlot, tomorrowSlot], daySlots: [freeSlot] });
    await openBookingDialog();

    const dayChips = screen.getAllByRole('button', { name: /^روز / });
    expect(dayChips.length).toBeGreaterThan(1);

    const requestedBefore = mockedApiRequest.mock.calls.filter(([url]) => String(url).includes('/slots')).length;
    fireEvent.click(dayChips[dayChips.length - 1]);

    await waitFor(() => {
      const requested = mockedApiRequest.mock.calls.filter(([url]) => String(url).includes('/slots')).length;
      expect(requested).toBe(requestedBefore + 1);
    });
  });
});
