import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import AppointmentDetailPage from './AppointmentDetailPage';
import { apiRequest } from '../../services/apiClient';
import { formatDateTime, formatToman } from '../tickets/ticketLabels';

vi.mock('../../services/apiClient', () => {
  class ApiError extends Error {
    status: number;
    code?: string;
    constructor(message: string, status: number, code?: string) {
      super(message);
      this.status = status;
      this.code = code;
    }
  }
  return { apiRequest: vi.fn(), apiDownload: vi.fn(), ApiError };
});

const mockedApiRequest = vi.mocked(apiRequest);

const futureDeadline = () => new Date(Date.now() + 15 * 60 * 1000).toISOString();

const baseAppointment = {
  id: 501,
  status: 'PENDING_PAYMENT',
  sessionType: 'VIRTUAL',
  doctor: { id: 12, name: 'دکتر مریم احمدی', specialty: { id: 3, name: 'قلب' } },
  startAt: '2026-12-17T09:00:00.000Z',
  endAt: '2026-12-17T09:30:00.000Z',
  priceAmount: 400000,
  priceCurrency: 'IRT',
  paymentExpiresAt: futureDeadline(),
  reminderIds: [],
  assessmentShared: false
};

interface BackendOptions {
  appointment?: Record<string, unknown>;
  wallet?: Record<string, unknown>;
  payError?: unknown;
  payResponse?: unknown;
  confirmOnPay?: boolean;
  expireOnSecondGet?: boolean;
  paymentGate?: Promise<void>;
  reviewResponse?: Record<string, unknown>;
  reviewError?: unknown;
  session?: Record<string, unknown>;
  sessionError?: unknown;
}

function createBackend(options: BackendOptions = {}) {
  const state = {
    appointment: { ...baseAppointment, ...(options.appointment ?? {}) } as Record<string, any>,
    wallet: {
      id: 1,
      balance: '500000.00',
      currency: 'IRT',
      ...(options.wallet ?? {})
    } as Record<string, any>,
    getCount: 0
  };

  mockedApiRequest.mockImplementation(
    async (url: string, init?: { method?: string; body?: unknown }) => {
      const method = init?.method ?? 'GET';
      if (url === `/appointments/${state.appointment.id}/review` && method === 'POST') {
        if (options.reviewError) return Promise.reject(options.reviewError);
        return (
          options.reviewResponse ?? {
            id: 77,
            rating: 5,
            comment: null,
            createdAt: '2026-12-17T10:00:00Z'
          }
        ) as never;
      }
      if (url === `/appointments/${state.appointment.id}/cancel` && method === 'PATCH') {
        state.appointment = { ...state.appointment, status: 'CANCELLED' };
        return state.appointment as never;
      }
      if (url === `/payments/appointments/${state.appointment.id}/wallet` && method === 'POST') {
        if (options.payError) return Promise.reject(options.payError);
        if (options.paymentGate) await options.paymentGate;
        if (options.confirmOnPay !== false) {
          state.appointment = {
            ...state.appointment,
            status: 'CONFIRMED',
            paymentExpiresAt: null
          };
          state.wallet = {
            ...state.wallet,
            balance: String(
              Number(state.wallet.balance) - Number(state.appointment.priceAmount)
            )
          };
        }
        return (
          options.payResponse ?? {
            id: 9001,
            status: 'APPROVED',
            amount: state.appointment.priceAmount,
            currency: 'IRT',
            appointmentId: state.appointment.id,
            appointmentStatus: state.appointment.status
          }
        ) as never;
      }
      if (url === `/appointments/${state.appointment.id}/session` && method === 'GET') {
        if (options.sessionError) return Promise.reject(options.sessionError);
        return (options.session ?? {}) as never;
      }
      if (url === `/appointments/${state.appointment.id}` && method === 'GET') {
        state.getCount += 1;
        if (options.expireOnSecondGet && state.getCount > 1) {
          state.appointment = { ...state.appointment, status: 'EXPIRED' };
        }
        return state.appointment as never;
      }
      if (url === '/wallet' && method === 'GET') return state.wallet as never;
      if (url.startsWith('/wallet/transactions')) {
        return {
          content: [],
          page: 0,
          size: 5,
          totalElements: 0,
          totalPages: 0
        } as never;
      }
      return {} as never;
    }
  );

  return state;
}

async function flushAsync() {
  await act(async () => {
    await Promise.resolve();
    await Promise.resolve();
    await Promise.resolve();
  });
}

describe('AppointmentDetailPage', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
  });

  afterEach(() => {
    cleanup();
    vi.useRealTimers();
  });

  it('shows PENDING_PAYMENT details, deadline, countdown, price and wallet balance with no gateway option', async () => {
    createBackend();
    render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);

    expect(await screen.findByTestId('appointment-status')).toBeDefined();
    expect(screen.getByTestId('appointment-status').textContent).toBe('در انتظار پرداخت');
    expect(screen.getByText('دکتر مریم احمدی')).toBeDefined();
    expect(screen.getByText(/ویزیت مجازی/)).toBeDefined();
    expect(screen.getByTestId('appointment-price').textContent).toContain(formatToman(400000));
    expect(screen.getByTestId('payment-deadline').textContent).toContain(
      formatDateTime(baseAppointment.paymentExpiresAt)
    );
    expect(screen.getByTestId('payment-countdown').textContent).toMatch(/[۰-۹]{2}:[۰-۹]{2}/);
    expect((await screen.findByTestId('wallet-balance')).textContent).toBe(formatToman(500000));
    expect(screen.getByRole('button', { name: 'پرداخت از کیف پول' })).toBeDefined();
    expect(screen.queryByText(/Mock Gateway|درگاه پرداخت|gateway/i)).toBeNull();
  });

  it('pays from wallet, refreshes appointment and wallet, and confirms only after backend CONFIRMED', async () => {
    const state = createBackend();
    render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);

    await screen.findByTestId('payment-countdown');
    fireEvent.click(screen.getByRole('button', { name: 'پرداخت از کیف پول' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/payments/appointments/501/wallet', {
        method: 'POST'
      });
    });
    expect(await screen.findByText('پرداخت با موفقیت انجام شد و نوبت تأیید شد.')).toBeDefined();
    expect(screen.getByTestId('appointment-status').textContent).toBe('تأییدشده');
    expect(state.getCount).toBeGreaterThanOrEqual(2);
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => url === '/wallet').length
    ).toBeGreaterThanOrEqual(2);
    expect(
      mockedApiRequest.mock.calls.some(([url]) => String(url).startsWith('/wallet/transactions'))
    ).toBe(true);
  });

  it('reloads session details after wallet payment confirms a virtual appointment', async () => {
    createBackend({
      session: {
        sessionType: 'VIRTUAL',
        joinUrl: 'https://meet.example.test/room-after-pay',
        startAt: baseAppointment.startAt,
        endAt: baseAppointment.endAt,
        status: 'CONFIRMED'
      }
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    await screen.findByTestId('payment-countdown');
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(0);

    fireEvent.click(screen.getByRole('button', { name: 'پرداخت از کیف پول' }));

    expect(await screen.findByText('پرداخت با موفقیت انجام شد و نوبت تأیید شد.')).toBeDefined();
    expect((await screen.findByTestId('session-join-url')).textContent).toContain(
      'https://meet.example.test/room-after-pay'
    );
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(1);
  });

  it('does not show CONFIRMED or success when payment returns but appointment is still pending', async () => {
    createBackend({
      confirmOnPay: false,
      payResponse: {
        id: 9001,
        status: 'APPROVED',
        appointmentId: 501,
        appointmentStatus: 'CONFIRMED'
      }
    });
    render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);

    await screen.findByTestId('payment-countdown');
    fireEvent.click(screen.getByRole('button', { name: 'پرداخت از کیف پول' }));

    expect(
      await screen.findByText(/پرداخت ثبت شد اما وضعیت نوبت هنوز تأیید نشده است/)
    ).toBeDefined();
    expect(screen.getByTestId('appointment-status').textContent).toBe('در انتظار پرداخت');
    expect(screen.queryByText('پرداخت با موفقیت انجام شد و نوبت تأیید شد.')).toBeNull();
  });

  it('handles insufficient balance with a Persian message and navigates to wallet with return context', async () => {
    createBackend({
      payError: {
        status: 422,
        code: 'BIZ-010',
        message: 'موجودی کیف پول برای این برداشت کافی نیست'
      }
    });
    const onNavigate = vi.fn();
    render(<AppointmentDetailPage appointmentId={501} onNavigate={onNavigate} />);

    await screen.findByTestId('payment-countdown');
    fireEvent.click(screen.getByRole('button', { name: 'پرداخت از کیف پول' }));

    expect(
      await screen.findByText('موجودی کیف پول برای این برداشت کافی نیست')
    ).toBeDefined();
    expect(screen.getByTestId('appointment-status').textContent).toBe('در انتظار پرداخت');
    fireEvent.click(screen.getByTestId('go-to-wallet'));
    expect(onNavigate).toHaveBeenCalledWith('wallet', { returnAppointmentId: 501 });
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).startsWith('/payments/'))
    ).toHaveLength(1);
  });

  it('does not treat a non-balance BIZ-010 payment error as insufficient balance', async () => {
    createBackend({
      payError: {
        status: 422,
        code: 'BIZ-010',
        message: 'سیاست کارمزد نوبت هنوز توسط مدیر پیکربندی نشده است'
      }
    });
    render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);

    await screen.findByTestId('payment-countdown');
    fireEvent.click(screen.getByRole('button', { name: 'پرداخت از کیف پول' }));

    expect(
      await screen.findByText('سیاست کارمزد نوبت هنوز توسط مدیر پیکربندی نشده است')
    ).toBeDefined();
    expect(screen.queryByTestId('go-to-wallet')).toBeNull();
    expect(
      screen.queryByText('موجودی کیف پول برای این پرداخت کافی نیست. پس از شارژ کیف پول به این صفحه بازگردید.')
    ).toBeNull();
    expect(screen.getByTestId('appointment-status').textContent).toBe('در انتظار پرداخت');
  });

  it('reloads appointment and wallet data when returning from wallet after top-up', async () => {
    const state = createBackend({ wallet: { balance: '50000.00' } });
    const first = render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);
    expect((await screen.findByTestId('wallet-balance')).textContent).toBe(formatToman(50000));
    first.unmount();

    state.wallet = { ...state.wallet, balance: '500000.00' };
    render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);

    expect((await screen.findByTestId('wallet-balance')).textContent).toBe(formatToman(500000));
    expect(state.getCount).toBe(2);
  });

  it('prevents duplicate wallet payment requests', async () => {
    let releasePayment!: () => void;
    const paymentGate = new Promise<void>((resolve) => {
      releasePayment = resolve;
    });
    createBackend({ paymentGate });
    render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);

    await screen.findByTestId('payment-countdown');
    const payButton = screen.getByRole('button', { name: 'پرداخت از کیف پول' });
    fireEvent.click(payButton);
    fireEvent.click(payButton);
    fireEvent.click(screen.getByRole('button', { name: 'در حال پرداخت...' }));

    await waitFor(() => {
      const payCalls = mockedApiRequest.mock.calls.filter(
        ([url]) => url === '/payments/appointments/501/wallet'
      );
      expect(payCalls).toHaveLength(1);
    });

    await act(async () => {
      releasePayment();
    });
    expect(await screen.findByText('پرداخت با موفقیت انجام شد و نوبت تأیید شد.')).toBeDefined();
  });

  it('disables payment safely when paymentExpiresAt is missing or invalid', async () => {
    createBackend({ appointment: { paymentExpiresAt: null } });
    render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);

    expect(
      await screen.findByText(
        'مهلت پرداخت این نوبت نامعتبر یا ناموجود است؛ امکان پرداخت وجود ندارد.'
      )
    ).toBeDefined();
    expect(
      (screen.getByRole('button', { name: 'پرداخت از کیف پول' }) as HTMLButtonElement).disabled
    ).toBe(true);
  });

  it('reaches zero, refreshes from backend and shows EXPIRED without submitting payment', async () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-16T10:00:00.000Z'));
    const state = createBackend({
      appointment: { paymentExpiresAt: '2026-12-16T10:00:03.000Z' },
      expireOnSecondGet: true
    });
    render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);
    await flushAsync();

    expect(screen.getByTestId('payment-countdown').textContent).toBe('۰۰:۰۳');
    expect(
      (screen.getByRole('button', { name: 'پرداخت از کیف پول' }) as HTMLButtonElement).disabled
    ).toBe(false);

    await act(async () => {
      vi.advanceTimersByTime(3000);
    });
    await flushAsync();
    await flushAsync();

    expect(screen.getByTestId('appointment-status').textContent).toBe('منقضی‌شده');
    expect(screen.queryByRole('button', { name: 'پرداخت از کیف پول' })).toBeNull();
    expect(state.getCount).toBeGreaterThanOrEqual(2);
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).startsWith('/payments/'))
    ).toHaveLength(0);
  });

  it('uses a bounded refresh strategy if backend still reports PENDING_PAYMENT after deadline', async () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-16T10:00:00.000Z'));
    const state = createBackend({
      appointment: { paymentExpiresAt: '2026-12-16T10:00:02.000Z' }
    });
    render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);
    await flushAsync();
    expect(state.getCount).toBe(1);

    await act(async () => {
      vi.advanceTimersByTime(2000);
    });
    await flushAsync();
    expect(state.getCount).toBe(2);
    expect(screen.getByTestId('payment-countdown').textContent).toBe('۰۰:۰۰');
    expect(
      (screen.getByRole('button', { name: 'پرداخت از کیف پول' }) as HTMLButtonElement).disabled
    ).toBe(true);

    await act(async () => {
      vi.advanceTimersByTime(1500);
    });
    await flushAsync();
    expect(state.getCount).toBe(3);

    await act(async () => {
      vi.advanceTimersByTime(1500);
    });
    await flushAsync();
    expect(state.getCount).toBe(4);

    await act(async () => {
      vi.advanceTimersByTime(10000);
    });
    await flushAsync();
    expect(state.getCount).toBe(4);
    expect(screen.getByTestId('appointment-status').textContent).toBe('در انتظار پرداخت');
    expect(
      (screen.getByRole('button', { name: 'پرداخت از کیف پول' }) as HTMLButtonElement).disabled
    ).toBe(true);
  });

  it('cancels a pending-payment appointment through the existing API without payment action', async () => {
    createBackend();
    render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);
    await screen.findByTestId('payment-countdown');

    fireEvent.click(screen.getByRole('button', { name: 'لغو نوبت' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText(/مبلغی از شما کسر نمی‌شود/)).toBeDefined();
    fireEvent.click(within(dialog).getByRole('button', { name: 'لغو نوبت' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/cancel', {
        method: 'PATCH',
        body: {}
      });
    });
    expect(await screen.findByText('نوبت با موفقیت لغو شد.')).toBeDefined();
    expect(screen.getByTestId('appointment-status').textContent).toBe('لغوشده');
    expect(screen.queryByRole('button', { name: 'پرداخت از کیف پول' })).toBeNull();
  });

  it('renders CONFIRMED historical appointments without a price snapshot, EXPIRED and CANCELLED', async () => {
    const confirmed = createBackend({
      appointment: {
        status: 'CONFIRMED',
        priceAmount: null,
        priceCurrency: null,
        paymentExpiresAt: null
      }
    });
    const confirmedView = render(
      <AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />
    );
    expect((await screen.findByTestId('appointment-status')).textContent).toBe('تأییدشده');
    expect(screen.getByText('دکتر مریم احمدی')).toBeDefined();
    expect(screen.getByText(/قیمت برای این نوبت ثبت نشده است/)).toBeDefined();
    expect(screen.getByText(/نوبت شما تأیید شده است/)).toBeDefined();
    expect(screen.queryByRole('button', { name: 'پرداخت از کیف پول' })).toBeNull();
    expect(confirmed.getCount).toBe(1);
    confirmedView.unmount();
    cleanup();

    createBackend({
      appointment: { status: 'EXPIRED', paymentExpiresAt: null }
    });
    const expiredView = render(
      <AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />
    );
    expect((await screen.findByTestId('appointment-status')).textContent).toBe('منقضی‌شده');
    expect(screen.getByText(/مهلت پرداخت این نوبت تمام شده است/)).toBeDefined();
    expect(screen.queryByRole('button', { name: 'پرداخت از کیف پول' })).toBeNull();
    expiredView.unmount();
    cleanup();

    createBackend({
      appointment: { status: 'CANCELLED', paymentExpiresAt: null }
    });
    render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);
    expect((await screen.findByTestId('appointment-status')).textContent).toBe('لغوشده');
    expect(screen.getByText(/این نوبت لغو شده است/)).toBeDefined();
    expect(screen.queryByRole('button', { name: 'پرداخت از کیف پول' })).toBeNull();
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).startsWith('/payments/'))
    ).toHaveLength(0);
  });

  it('shows the review form for a completed patient appointment and pending approval after submit', async () => {
    createBackend({
      appointment: { status: 'COMPLETED', paymentExpiresAt: null }
    });
    render(
      <AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />
    );

    expect(await screen.findByText('ثبت نظر و امتیاز')).toBeDefined();
    fireEvent.click(screen.getByLabelText('امتیاز ۵'));
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    const pending = await screen.findByTestId('review-pending-approval');
    expect(pending.textContent).toContain('تأیید مدیر');
    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/review', {
      method: 'POST',
      body: { rating: 5 }
    });
    expect((await screen.findByTestId('appointment-status')).textContent).toBe('تکمیل‌شده');
  });

  it('does not show the review form for non-completed appointments', async () => {
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null }
    });
    render(
      <AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />
    );

    expect((await screen.findByTestId('appointment-status')).textContent).toBe('تأییدشده');
    expect(screen.queryByText('ثبت نظر و امتیاز')).toBeNull();
    expect(screen.queryByTestId('review-form')).toBeNull();
    expect((screen.getByRole('button', { name: 'لغو نوبت' }) as HTMLButtonElement).disabled).toBe(
      false
    );
  });

  it('does not show the review form to doctor or admin users', async () => {
    createBackend({
      appointment: { status: 'COMPLETED', paymentExpiresAt: null }
    });
    const doctorView = render(
      <AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />
    );
    expect((await screen.findByTestId('appointment-status')).textContent).toBe('تکمیل‌شده');
    expect(screen.queryByText('ثبت نظر و امتیاز')).toBeNull();
    expect(screen.queryByTestId('review-form')).toBeNull();
    doctorView.unmount();
    cleanup();

    createBackend({
      appointment: { status: 'COMPLETED', paymentExpiresAt: null }
    });
    render(
      <AppointmentDetailPage appointmentId={501} role="ADMIN" onNavigate={vi.fn()} />
    );
    expect((await screen.findByTestId('appointment-status')).textContent).toBe('تکمیل‌شده');
    expect(screen.queryByText('ثبت نظر و امتیاز')).toBeNull();
    expect(screen.queryByTestId('review-form')).toBeNull();
  });

  it('shows complete patient details, payment summary, timestamps and in-person clinic address', async () => {
    const onNavigate = vi.fn();
    createBackend({
      appointment: {
        status: 'CONFIRMED',
        sessionType: 'IN_PERSON',
        paymentExpiresAt: null,
        reason: '  درد زانو  ',
        createdAt: '2026-12-10T08:00:00.000Z',
        updatedAt: '2026-12-11T09:00:00.000Z',
        payment: {
          status: 'APPROVED',
          amount: 400000,
          currency: 'IRT',
          paidAt: '2026-12-10T08:05:00.000Z'
        }
      },
      session: {
        sessionType: 'IN_PERSON',
        locationAddress: 'تهران، ولیعصر، پلاک ۱۰',
        startAt: baseAppointment.startAt,
        endAt: baseAppointment.endAt,
        status: 'CONFIRMED'
      }
    });
    render(
      <AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={onNavigate} />
    );

    expect((await screen.findByTestId('appointment-id')).textContent).toContain('#501');
    expect(screen.getByTestId('appointment-duration').textContent).toContain('۳۰ دقیقه');
    expect(screen.getByTestId('appointment-start-time').textContent).toContain('ساعت شروع:');
    expect(screen.getByTestId('appointment-end-time').textContent).toContain('ساعت پایان:');
    expect(screen.getByTestId('appointment-reason').textContent).toContain('درد زانو');
    expect(screen.getByTestId('appointment-payment-status').textContent).toContain('پرداخت‌شده');
    expect(screen.getByTestId('appointment-payment-amount').textContent).toContain(
      formatToman(400000)
    );
    expect(screen.getByTestId('appointment-payment-currency').textContent).toContain('تومان');
    expect(screen.getByTestId('appointment-paid-at').textContent).toContain(formatDateTime('2026-12-10T08:05:00.000Z'));
    expect(screen.getByTestId('appointment-created-at')).toBeDefined();
    expect(screen.getByTestId('appointment-updated-at')).toBeDefined();
    expect((await screen.findByTestId('session-address')).textContent).toContain('تهران، ولیعصر، پلاک ۱۰');
    expect(screen.getByRole('button', { name: /مشاهده پروفایل و نظرات پزشک/ })).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /مشاهده پروفایل و نظرات پزشک/ }));
    expect(onNavigate).toHaveBeenCalledWith('doctor-profile', { id: 12 });
  });

  it('handles a null payment summary for a patient without showing payment details', async () => {
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null, payment: null }
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    expect((await screen.findByTestId('appointment-payment-status')).textContent).toContain(
      'بدون اطلاعات پرداخت'
    );
    expect(screen.queryByTestId('appointment-payment-amount')).toBeNull();
    expect(screen.queryByTestId('appointment-payment-currency')).toBeNull();
    expect(screen.queryByTestId('appointment-paid-at')).toBeNull();
  });

  it('shows the virtual join link only when the session endpoint returns it', async () => {
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      session: {
        sessionType: 'VIRTUAL',
        joinUrl: 'https://meet.example.test/room-1',
        startAt: baseAppointment.startAt,
        endAt: baseAppointment.endAt,
        status: 'CONFIRMED'
      }
    });
    const first = render(
      <AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />
    );
    expect((await screen.findByTestId('session-join-url')).textContent).toContain(
      'https://meet.example.test/room-1'
    );
    first.unmount();
    cleanup();

    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      sessionError: {
        status: 403,
        code: 'AUTH-012',
        message: 'لینک جلسه از ۱۵ دقیقه پیش از شروع در دسترس است'
      }
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);
    expect((await screen.findByTestId('session-unavailable')).textContent).toContain(
      'از ۱۵ دقیقه پیش از شروع'
    );
    expect(screen.queryByTestId('session-join-url')).toBeNull();
  });

  it('does not request session info for cancelled, expired or completed appointments', async () => {
    for (const status of ['CANCELLED', 'EXPIRED', 'COMPLETED']) {
      createBackend({ appointment: { status, paymentExpiresAt: null } });
      const view = render(
        <AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />
      );
      expect((await screen.findByTestId('appointment-status')).textContent).toBe(
        status === 'CANCELLED' ? 'لغوشده' : status === 'EXPIRED' ? 'منقضی‌شده' : 'تکمیل‌شده'
      );
      expect(
        mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
      ).toHaveLength(0);
      view.unmount();
      cleanup();
    }
  });

  it('shows a clear notice when the session endpoint answers 409 BIZ-004', async () => {
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      sessionError: {
        status: 409,
        code: 'BIZ-004',
        message: 'این نوبت لغو یا تکمیل شده است'
      }
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    expect((await screen.findByTestId('session-unavailable')).textContent).toContain(
      'لغو یا تکمیل شده است'
    );
    expect(screen.queryByTestId('session-join-url')).toBeNull();
    expect(screen.queryByTestId('session-error')).toBeNull();
  });

  it('does not treat an unrelated 403 as the session window restriction', async () => {
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      sessionError: {
        status: 403,
        code: 'AUTH-011',
        message: 'شما به این بخش دسترسی ندارید'
      }
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    expect((await screen.findByTestId('session-error')).textContent).toContain(
      'دسترسی ندارید'
    );
    expect(screen.queryByTestId('session-unavailable')).toBeNull();
    expect(screen.queryByTestId('session-join-url')).toBeNull();
  });

  it('shows a privacy-safe doctor view with patient name only and no patient actions or wallet', async () => {
    const onNavigate = vi.fn();
    createBackend({
      appointment: {
        status: 'CONFIRMED',
        paymentExpiresAt: null,
        reason: 'درد زانو',
        patient: { id: 42, name: 'سارا محمدی' },
        payment: {
          status: 'APPROVED',
          amount: 400000,
          currency: 'IRT',
          paidAt: '2026-12-10T08:05:00.000Z'
        }
      },
      session: {
        sessionType: 'VIRTUAL',
        joinUrl: 'https://meet.example.test/doctor-room',
        startAt: baseAppointment.startAt,
        endAt: baseAppointment.endAt,
        status: 'CONFIRMED'
      }
    });
    render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={onNavigate} />);

    expect((await screen.findByTestId('detail-patient-name')).textContent).toBe('بیمار: سارا محمدی');
    expect(screen.getByTestId('appointment-reason').textContent).toContain('درد زانو');
    expect(screen.queryByTestId('wallet-balance')).toBeNull();
    expect(screen.queryByRole('button', { name: 'پرداخت از کیف پول' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'لغو نوبت' })).toBeNull();
    expect(screen.queryByText('ثبت نظر و امتیاز')).toBeNull();
    expect(screen.queryByText(/0912/)).toBeNull();
    expect(screen.queryByTestId('appointment-payment-status')).toBeNull();
    expect(screen.queryByTestId('appointment-payment-amount')).toBeNull();
    expect(screen.queryByTestId('appointment-payment-currency')).toBeNull();
    expect(screen.queryByTestId('appointment-paid-at')).toBeNull();
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).startsWith('/wallet'))
    ).toHaveLength(0);
    expect((await screen.findByTestId('session-join-url')).textContent).toContain(
      'https://meet.example.test/doctor-room'
    );
    fireEvent.click(screen.getByRole('button', { name: 'بازگشت' }));
    expect(onNavigate).toHaveBeenCalledWith('doctor-dashboard');
  });

  it('does not load wallet or session for a doctor viewing a pending-payment appointment', async () => {
    createBackend({
      appointment: {
        patient: { id: 42, name: 'سارا محمدی' }
      }
    });
    render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

    expect(await screen.findByTestId('doctor-pending-payment')).toBeDefined();
    expect(screen.queryByTestId('wallet-balance')).toBeNull();
    expect(screen.queryByRole('button', { name: 'پرداخت از کیف پول' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'لغو نوبت' })).toBeNull();
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).startsWith('/wallet'))
    ).toHaveLength(0);
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(0);
  });

  it('shows EXPIRED state without payment when deadline passed during wallet top-up on return', async () => {
    createBackend({
      appointment: { status: 'EXPIRED', paymentExpiresAt: futureDeadline() }
    });
    render(<AppointmentDetailPage appointmentId={501} onNavigate={vi.fn()} />);

    expect((await screen.findByTestId('appointment-status')).textContent).toBe('منقضی‌شده');
    expect(screen.getByText(/مهلت پرداخت این نوبت تمام شده است/)).toBeDefined();
    expect(screen.queryByRole('button', { name: 'پرداخت از کیف پول' })).toBeNull();
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).startsWith('/payments/'))
    ).toHaveLength(0);
  });
});
