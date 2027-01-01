import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import DoctorBookingPage from './DoctorBookingPage';
import { apiRequest } from '../../services/apiClient';
import { formatToman } from '../tickets/ticketLabels';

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
  inPersonFee: 600000,
  virtualFee: 400000,
  currency: 'IRT',
  firstAvailableSlot: freeSlot.startAt
};

const doctorWithoutSlot = {
  id: 13,
  name: 'دکتر رضا کریمی',
  specialty: { id: 4, name: 'پوست' },
  inPersonFee: 500000,
  virtualFee: 350000,
  currency: 'IRT',
  firstAvailableSlot: null
};

const defaultPreview = (overrides: Record<string, unknown> = {}) => ({
  doctor: { id: 12, name: 'دکتر مریم احمدی', specialty: { id: 3, name: 'قلب' } },
  slot: { id: 1, startAt: freeSlot.startAt, endAt: freeSlot.endAt },
  sessionType: 'VIRTUAL',
  attendance: { method: 'VIDEO' },
  assessmentShared: false,
  reminderLeadTimeMinutes: 60,
  priceAmount: 400000,
  priceCurrency: 'IRT',
  paymentTimeoutMinutes: 15,
  ...overrides
});

const defaultBooked = (overrides: Record<string, unknown> = {}) => ({
  id: 501,
  status: 'PENDING_PAYMENT',
  sessionType: 'VIRTUAL',
  doctor: { id: 12, name: 'دکتر مریم احمدی', specialty: { id: 3, name: 'قلب' } },
  startAt: freeSlot.startAt,
  endAt: freeSlot.endAt,
  assessmentShared: false,
  rescheduledFromId: null,
  reminderIds: [],
  priceAmount: 400000,
  priceCurrency: 'IRT',
  paymentExpiresAt: new Date(Date.now() + 15 * 60 * 1000).toISOString(),
  ...overrides
});

/** Answers specialties, doctors, slots, preview and booking requests. */
function mockBackend(
  options: {
    doctors?: unknown[];
    totalPages?: number;
    specialties?: unknown[];
    windowSlots?: unknown[];
    daySlots?: unknown[];
    slotsTotalPages?: number;
    preview?: Record<string, unknown>;
    previewError?: unknown;
    booked?: Record<string, unknown>;
    bookError?: unknown;
  } = {}
) {
  mockedApiRequest.mockImplementation(async (url: string) => {
    if (url === '/specialties') return (options.specialties ?? []) as never;
    if (url === '/doctors' || url.startsWith('/doctors?')) {
      return {
        content: options.doctors ?? [doctorWithSlot, doctorWithoutSlot],
        page: 0,
        size: 20,
        totalElements: (options.doctors ?? [doctorWithSlot, doctorWithoutSlot]).length,
        totalPages: options.totalPages ?? 1
      } as never;
    }
    if (url.includes('/slots')) {
      const query = new URLSearchParams(url.split('?')[1] ?? '');
      const windowRequest = query.get('from') !== query.get('to');
      const slots = windowRequest
        ? options.windowSlots ?? options.daySlots ?? []
        : options.daySlots ?? [];
      return {
        content: slots,
        page: Number(query.get('page') ?? 0),
        size: Number(query.get('size') ?? 20),
        totalElements: slots.length,
        totalPages: options.slotsTotalPages ?? 1
      } as never;
    }
    if (url === '/appointments/preview') {
      if (options.previewError) return Promise.reject(options.previewError);
      return defaultPreview(options.preview) as never;
    }
    if (url === '/appointments') {
      if (options.bookError) return Promise.reject(options.bookError);
      return defaultBooked(options.booked) as never;
    }
    return {} as never;
  });
}

async function openBookingDialog(onNavigate?: (screenId: string, params?: Record<string, unknown>) => void) {
  render(<DoctorBookingPage onNavigate={onNavigate} />);
  const buttons = await screen.findAllByRole('button', { name: /مشاهده زمان‌ها و رزرو/ });
  fireEvent.click(buttons[0]);
  await screen.findAllByTestId('slot-chip');
}

async function previewAvailableSlot() {
  fireEvent.click(slotChip('AVAILABLE')!);
  await waitFor(() => expect(slotChip('AVAILABLE')?.dataset.selected).toBe('true'));
  fireEvent.click(screen.getByRole('button', { name: 'مشاهده پیش‌نمایش و ادامه' }));
  await screen.findByTestId('booking-preview');
}

function slotChip(status: string) {
  return screen.getAllByTestId('slot-chip').find((chip) => chip.dataset.status === status);
}

describe('DoctorBookingPage', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
  });

  afterEach(() => {
    cleanup();
  });

  it('shows the first bookable window and the no-availability message per doctor', async () => {
    mockBackend({ daySlots: [freeSlot] });
    render(<DoctorBookingPage />);

    expect(await screen.findByText(/اولین نوبت آزاد:/)).toBeDefined();
    expect(screen.getAllByText('در حال حاضر نوبت آزادی وجود ندارد.').length).toBeGreaterThan(0);
  });

  it('displays in-person and virtual prices for each doctor', async () => {
    mockBackend({ daySlots: [freeSlot] });
    render(<DoctorBookingPage />);

    expect((await screen.findByTestId('doctor-in-person-fee-12')).textContent).toContain(
      formatToman(600000)
    );
    expect(screen.getByTestId('doctor-virtual-fee-12').textContent).toContain(
      formatToman(400000)
    );
  });

  it('handles missing or unconfigured prices without a bookable option', async () => {
    const noPriceDoctor = {
      id: 21,
      name: 'دکتر بدون تعرفه',
      specialty: { id: 5, name: 'عمومی' },
      inPersonFee: null,
      virtualFee: null,
      currency: 'IRT',
      firstAvailableSlot: freeSlot.startAt
    };
    const virtualMissingDoctor = {
      id: 22,
      name: 'دکتر فقط حضوری',
      specialty: { id: 6, name: 'ارتوپدی' },
      inPersonFee: 550000,
      virtualFee: null,
      currency: 'IRT',
      firstAvailableSlot: freeSlot.startAt
    };
    mockBackend({ doctors: [noPriceDoctor, virtualMissingDoctor], daySlots: [freeSlot] });
    render(<DoctorBookingPage />);

    expect(await screen.findByText('دکتر بدون تعرفه')).toBeDefined();
    const unavailableButtons = screen.getAllByRole('button', {
      name: 'تعرفه‌ای برای رزرو ثبت نشده'
    });
    expect((unavailableButtons[0] as HTMLButtonElement).disabled).toBe(true);
    expect(screen.getByTestId('doctor-in-person-fee-22').textContent).toContain(
      formatToman(550000)
    );
    expect(screen.getByTestId('doctor-virtual-fee-22').textContent).toContain(
      'تعرفه ثبت نشده — غیرقابل رزرو'
    );

    const bookableButtons = screen.getAllByRole('button', { name: /مشاهده زمان‌ها و رزرو/ });
    fireEvent.click(bookableButtons[bookableButtons.length - 1]);
    await screen.findAllByTestId('slot-chip');

    expect(screen.getByTestId('selected-session-fee').textContent).toContain(
      formatToman(550000)
    );
    expect(screen.getByTestId('selected-session-fee').textContent).toContain('ویزیت حضوری');
  });

  it('shows preview data with the backend preview price before booking', async () => {
    mockBackend({
      daySlots: [freeSlot],
      preview: { priceAmount: 450000, priceCurrency: 'IRT', paymentTimeoutMinutes: 15 }
    });
    await openBookingDialog();

    const previewButton = screen.getByRole('button', { name: 'مشاهده پیش‌نمایش و ادامه' });
    expect((previewButton as HTMLButtonElement).disabled).toBe(true);

    fireEvent.click(slotChip('AVAILABLE')!);
    await waitFor(() => expect(slotChip('AVAILABLE')?.dataset.selected).toBe('true'));
    expect((screen.getByRole('button', { name: 'مشاهده پیش‌نمایش و ادامه' }) as HTMLButtonElement).disabled).toBe(false);

    fireEvent.click(screen.getByRole('button', { name: 'مشاهده پیش‌نمایش و ادامه' }));
    expect(await screen.findByTestId('booking-preview')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/preview', {
      method: 'POST',
      body: { doctorId: 12, slotId: 1, sessionType: 'VIRTUAL' }
    });
    const previewCard = screen.getByTestId('booking-preview');
    expect(screen.getByTestId('preview-price').textContent).toContain(formatToman(450000));
    expect(within(previewCard).getByText(/دکتر مریم احمدی/)).toBeDefined();
    expect(within(previewCard).getByText(/ویزیت مجازی/)).toBeDefined();
    expect(screen.getByTestId('preview-timeout').textContent).toContain('۱۵ دقیقه');
  });

  it('books after preview, navigates to the pending-payment appointment and shows the returned deadline', async () => {
    const onNavigate = vi.fn();
    mockBackend({ daySlots: [freeSlot] });
    await openBookingDialog(onNavigate);
    await previewAvailableSlot();

    expect(screen.getByRole('button', { name: 'تأیید و رزرو نوبت' })).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'تأیید و رزرو نوبت' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments', {
        method: 'POST',
        body: { doctorId: 12, slotId: 1, sessionType: 'VIRTUAL' }
      });
    });
    await waitFor(() => {
      expect(onNavigate).toHaveBeenCalledWith('appointment-detail', { id: 501 });
    });
    expect(
      await screen.findByText(/نوبت ثبت شد و در انتظار پرداخت است\. مهلت پرداخت:/)
    ).toBeDefined();
    expect(screen.queryByText(/با موفقیت ثبت شد/)).toBeNull();
  });

  it('shows an unavailable-slot preview error and reloads the day', async () => {
    mockBackend({
      daySlots: [freeSlot],
      previewError: { status: 409, message: 'این بازه قبلاً رزرو شده است' }
    });
    await openBookingDialog();

    fireEvent.click(slotChip('AVAILABLE')!);
    await waitFor(() => expect(slotChip('AVAILABLE')?.dataset.selected).toBe('true'));
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/appointments/preview') {
        return Promise.reject({ status: 409, message: 'این بازه قبلاً رزرو شده است' });
      }
      if (url.includes('/slots')) {
        return {
          content: [bookedSlot],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1
        } as never;
      }
      return {} as never;
    });
    fireEvent.click(screen.getByRole('button', { name: 'مشاهده پیش‌نمایش و ادامه' }));

    expect(await screen.findByText('این بازه قبلاً رزرو شده است')).toBeDefined();
    await waitFor(() => expect(slotChip('BOOKED')).toBeDefined());
    expect(slotChip('AVAILABLE')).toBeUndefined();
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
    expect(
      (screen.getByRole('button', { name: 'مشاهده پیش‌نمایش و ادامه' }) as HTMLButtonElement)
        .disabled
    ).toBe(true);
  });

  it('says so when the doctor has no window at all', async () => {
    mockBackend({ windowSlots: [], daySlots: [] });
    render(<DoctorBookingPage />);
    fireEvent.click((await screen.findAllByRole('button', { name: /مشاهده زمان‌ها و رزرو/ }))[0]);

    await waitFor(() => {
      expect(
        screen.getAllByText('در حال حاضر نوبت آزادی وجود ندارد.').length
      ).toBeGreaterThan(0);
    });
    expect(screen.queryAllByTestId('slot-chip')).toHaveLength(0);
  });

  it('reports the booking conflict and reloads the day when the slot was taken meanwhile', async () => {
    mockBackend({ daySlots: [freeSlot] });
    await openBookingDialog();
    await previewAvailableSlot();

    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/appointments') {
        return Promise.reject({ status: 409, message: 'این بازه قبلاً رزرو شده است' });
      }
      if (url.includes('/slots')) {
        return {
          content: [bookedSlot],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1
        } as never;
      }
      return {} as never;
    });

    fireEvent.click(screen.getByRole('button', { name: 'تأیید و رزرو نوبت' }));

    expect(await screen.findByText('این بازه قبلاً رزرو شده است')).toBeDefined();
    await waitFor(() => expect(slotChip('BOOKED')).toBeDefined());
    expect(slotChip('AVAILABLE')).toBeUndefined();
    expect(screen.getByText(/همه زمان‌های این روز رزرو شده/)).toBeDefined();
  });

  it('prevents duplicate booking submissions', async () => {
    let releaseBooking!: () => void;
    const bookingGate = new Promise<void>((resolve) => {
      releaseBooking = resolve;
    });
    mockBackend({ daySlots: [freeSlot] });
    await openBookingDialog();
    await previewAvailableSlot();

    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/appointments') {
        await bookingGate;
        return defaultBooked() as never;
      }
      return {} as never;
    });

    const confirm = screen.getByRole('button', { name: 'تأیید و رزرو نوبت' });
    fireEvent.click(confirm);
    fireEvent.click(confirm);
    fireEvent.click(screen.getByRole('button', { name: 'در حال ثبت...' }));

    await waitFor(() => {
      expect(
        mockedApiRequest.mock.calls.filter(([url]) => url === '/appointments')
      ).toHaveLength(1);
    });

    await act(async () => {
      releaseBooking();
    });
    await waitFor(() => {
      expect(
        mockedApiRequest.mock.calls.filter(([url]) => url === '/appointments')
      ).toHaveLength(1);
    });
  });

  it('navigates to the doctor profile with the doctor id and shows ratings only when valid', async () => {
    const ratedDoctor = {
      ...doctorWithSlot,
      id: 15,
      name: 'دکتر Rated',
      ratingAverage: 4.5,
      ratingCount: 18
    };
    const unratedDoctor = { ...doctorWithoutSlot, id: 16, name: 'دکتر بدون امتیاز' };
    mockBackend({ doctors: [ratedDoctor, unratedDoctor], daySlots: [freeSlot] });
    const onNavigate = vi.fn();
    render(<DoctorBookingPage onNavigate={onNavigate} />);

    expect((await screen.findByTestId('doctor-rating-15')).textContent).toContain('از ۵');
    expect(screen.getByTestId('doctor-rating-15').textContent).toContain('۱۸ نظر');
    expect(screen.queryByTestId('doctor-rating-16')).toBeNull();

    const profileButtons = screen.getAllByRole('button', { name: 'مشاهده پروفایل و نظرات' });
    fireEvent.click(profileButtons[0]);
    expect(onNavigate).toHaveBeenCalledWith('doctor-profile', { id: 15 });
  });

  it('shows the complete confirmation preview before any booking request', async () => {
    mockBackend({
      daySlots: [freeSlot],
      preview: {
        attendance: {
          method: 'VIDEO',
          joinUrlAvailableFrom: freeSlot.startAt
        },
        paymentTimeoutMinutes: 15
      }
    });
    await openBookingDialog();
    await previewAvailableSlot();

    const previewCard = screen.getByTestId('booking-preview');
    expect(screen.getByTestId('preview-doctor-avatar').textContent).toBeTruthy();
    expect(within(previewCard).getByText(/دکتر مریم احمدی/)).toBeDefined();
    expect(screen.getByTestId('preview-doctor-specialty').textContent).toContain('قلب');
    expect(screen.getByTestId('preview-date').textContent).toContain('تاریخ:');
    expect(screen.getByTestId('preview-start-time').textContent).toContain('ساعت شروع:');
    expect(screen.getByTestId('preview-end-time').textContent).toContain('ساعت پایان:');
    expect(screen.getByTestId('preview-duration').textContent).toContain('۳۰ دقیقه');
    expect(screen.getByTestId('preview-session-type').textContent).toContain('ویزیت مجازی');
    expect(screen.getByTestId('preview-attendance').textContent).toContain('ویزیت آنلاین');
    expect(screen.getByTestId('preview-join-available').textContent).toContain('زمان در دسترس بودن لینک جلسه');
    expect(screen.getByTestId('preview-price').textContent).toContain(formatToman(400000));
    expect(within(previewCard).getByText(/واحد پول: تومان/)).toBeDefined();
    expect(screen.getByTestId('preview-timeout').textContent).toContain('۱۵ دقیقه');
    expect(screen.getByTestId('preview-conditions').textContent).toContain('مهلت پرداخت');
    expect(screen.getByLabelText('توضیح اختیاری برای پزشک (علت مراجعه)')).toBeDefined();
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => url === '/appointments')
    ).toHaveLength(0);
  });

  it('shows the clinic address in an in-person preview', async () => {
    const inPersonDoctor = { ...doctorWithSlot, virtualFee: null, inPersonFee: 600000 };
    mockBackend({
      doctors: [inPersonDoctor],
      daySlots: [freeSlot],
      preview: {
        sessionType: 'IN_PERSON',
        attendance: { method: 'IN_PERSON', locationAddress: 'تهران، ولیعصر، پلاک ۱۰' }
      }
    });
    await openBookingDialog();
    await previewAvailableSlot();

    expect(screen.getByTestId('preview-attendance').textContent).toContain('مراجعه حضوری');
    expect(screen.getByTestId('preview-clinic-address').textContent).toContain('تهران، ولیعصر، پلاک ۱۰');
  });

  it('returns to selection from preview without creating an appointment', async () => {
    mockBackend({ daySlots: [freeSlot] });
    await openBookingDialog();
    await previewAvailableSlot();

    fireEvent.click(screen.getByRole('button', { name: 'بازگشت و ویرایش انتخاب' }));

    expect(screen.queryByTestId('booking-preview')).toBeNull();
    expect(screen.getByRole('button', { name: 'مشاهده پیش‌نمایش و ادامه' })).toBeDefined();
    expect(slotChip('AVAILABLE')?.dataset.selected).toBe('true');
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => url === '/appointments')
    ).toHaveLength(0);
  });

  it('sends the trimmed patient reason only after confirmation', async () => {
    const onNavigate = vi.fn();
    mockBackend({ daySlots: [freeSlot] });
    await openBookingDialog(onNavigate);
    await previewAvailableSlot();

    fireEvent.change(screen.getByLabelText('توضیح اختیاری برای پزشک (علت مراجعه)'), {
      target: { value: '  درد زانو  ' }
    });
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => url === '/appointments')
    ).toHaveLength(0);

    fireEvent.click(screen.getByRole('button', { name: 'تأیید و رزرو نوبت' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments', {
        method: 'POST',
        body: {
          doctorId: 12,
          slotId: 1,
          sessionType: 'VIRTUAL',
          reason: 'درد زانو'
        }
      });
    });
  });

  it('does not show success or navigate when booking fails', async () => {
    const onNavigate = vi.fn();
    mockBackend({
      daySlots: [freeSlot],
      bookError: { status: 409, message: 'این بازه قبلاً رزرو شده است' }
    });
    await openBookingDialog(onNavigate);
    await previewAvailableSlot();

    fireEvent.click(screen.getByRole('button', { name: 'تأیید و رزرو نوبت' }));

    expect(await screen.findByText('این بازه قبلاً رزرو شده است')).toBeDefined();
    expect(onNavigate).not.toHaveBeenCalled();
    expect(screen.queryByText(/نوبت ثبت شد و در انتظار پرداخت است/)).toBeNull();
  });

  it('renders the pager and requests the next page of doctors', async () => {
    mockBackend({ daySlots: [freeSlot], totalPages: 3 });
    render(<DoctorBookingPage />);

    expect(await screen.findByRole('navigation', { name: 'صفحه‌بندی پزشکان' })).toBeTruthy();
    expect(mockedApiRequest).toHaveBeenCalledWith('/doctors?page=0&size=20');

    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/doctors?page=1&size=20');
    });
    expect(screen.getByText(/صفحه ۲ از ۳/)).toBeTruthy();
  });

  it('resets to the first page when the search text changes', async () => {
    mockBackend({ daySlots: [freeSlot], totalPages: 3 });
    render(<DoctorBookingPage />);

    await screen.findByRole('navigation', { name: 'صفحه‌بندی پزشکان' });
    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));
    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/doctors?page=1&size=20');
    });

    fireEvent.change(screen.getByLabelText('جستجوی نام پزشک یا تخصص'), {
      target: { value: 'مریم' }
    });

    await waitFor(() => {
      const urls = mockedApiRequest.mock.calls.map(([url]) => String(url));
      expect(urls).toContain('/doctors?q=%D9%85%D8%B1%DB%8C%D9%85&page=0&size=20');
    });
  });

  it('resets to the first page when the specialty filter changes', async () => {
    mockBackend({
      daySlots: [freeSlot],
      totalPages: 3,
      specialties: [{ id: 3, name: 'قلب' }]
    });
    render(<DoctorBookingPage />);

    await screen.findByRole('navigation', { name: 'صفحه‌بندی پزشکان' });
    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));
    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/doctors?page=1&size=20');
    });

    fireEvent.mouseDown(screen.getByRole('combobox'));
    fireEvent.click(await screen.findByRole('option', { name: 'قلب' }));

    await waitFor(() => {
      const urls = mockedApiRequest.mock.calls.map(([url]) => String(url));
      expect(urls).toContain('/doctors?specialtyId=3&page=0&size=20');
    });
  });

  it('renders the slot pager and requests the next page of day slots', async () => {
    mockBackend({ daySlots: [freeSlot], slotsTotalPages: 3 });
    await openBookingDialog();

    const pager = screen.getByRole('navigation', { name: 'صفحه‌بندی زمان‌های پزشک' });
    expect(pager).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => {
      const urls = mockedApiRequest.mock.calls.map(([url]) => String(url));
      expect(
        urls.some((url) => url.includes('/slots') && url.includes('page=1&size=20'))
      ).toBe(true);
    });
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
