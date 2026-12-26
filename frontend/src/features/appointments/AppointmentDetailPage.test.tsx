import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import AppointmentDetailPage from './AppointmentDetailPage';
import { apiRequest } from '../../services/apiClient';
import { loadJitsiExternalApi } from '../../services/jitsiExternalApi';
import { formatDateTime, formatToman } from '../tickets/ticketLabels';

vi.mock('../../services/jitsiExternalApi', () => ({
  loadJitsiExternalApi: vi.fn()
}));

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
const mockedLoadJitsiExternalApi = vi.mocked(loadJitsiExternalApi);

type JitsiListener = (...args: unknown[]) => void;

interface FakeJitsiOptions {
  roomName: string;
  parentNode: HTMLElement;
  jwt: string;
  onload?: () => void;
}

class FakeJitsiMeetExternalAPI {
  static instances: FakeJitsiMeetExternalAPI[] = [];
  domain: string;
  options: FakeJitsiOptions;
  disposed = false;
  listeners = new Map<string, JitsiListener[]>();
  removedListeners: Array<{ event: string; listener: JitsiListener }> = [];

  constructor(domain: string, options: FakeJitsiOptions) {
    this.domain = domain;
    this.options = options;
    FakeJitsiMeetExternalAPI.instances.push(this);
    options.onload?.();
  }

  addListener(event: string, listener: JitsiListener) {
    const current = this.listeners.get(event) ?? [];
    current.push(listener);
    this.listeners.set(event, current);
  }

  removeListener(event: string, listener: JitsiListener) {
    this.removedListeners.push({ event, listener });
    const current = this.listeners.get(event) ?? [];
    this.listeners.set(event, current.filter((item) => item !== listener));
  }

  dispose() {
    this.disposed = true;
  }
}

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
  sessionResponses?: Array<Record<string, unknown>>;
  sessionError?: unknown;
  sessionGate?: Promise<void>;
  fallbackLink?: Record<string, unknown> | null;
  fallbackError?: unknown;
  fallbackPutResponse?: Record<string, unknown>;
  fallbackPutError?: unknown;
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
    getCount: 0,
    sessionCount: 0,
    fallbackLink: (options.fallbackLink ?? null) as Record<string, any> | null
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
      if (url === `/appointments/${state.appointment.id}/session/fallback-link`) {
        if (method === 'PUT') {
          if (options.fallbackPutError) return Promise.reject(options.fallbackPutError);
          const body = (init?.body ?? {}) as { url?: string };
          const response = (options.fallbackPutResponse ?? {
            appointmentId: state.appointment.id,
            url: body.url,
            expiresAt: new Date(Date.now() + 60 * 60 * 1000).toISOString()
          }) as Record<string, unknown>;
          state.fallbackLink = response;
          return response as never;
        }
        if (options.fallbackError) return Promise.reject(options.fallbackError);
        if (state.fallbackLink) return state.fallbackLink as never;
        return Promise.reject({
          status: 404,
          code: 'RES-001',
          message: 'لینک جایگزین برای این نوبت ثبت نشده است'
        }) as never;
      }
      if (url === `/appointments/${state.appointment.id}/session` && method === 'GET') {
        const sessionCall = state.sessionCount++;
        if (options.sessionGate) await options.sessionGate;
        if (options.sessionError) return Promise.reject(options.sessionError);
        if (options.sessionResponses) {
          return (options.sessionResponses[
            Math.min(sessionCall, options.sessionResponses.length - 1)
          ] ?? {}) as never;
        }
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

const withClipboard = (writeText: (value: string) => Promise<void>) => {
  Object.defineProperty(navigator, 'clipboard', {
    value: { writeText },
    configurable: true,
    writable: true
  });
};

const jaasSession = (overrides: Record<string, unknown> = {}) => ({
  sessionType: 'VIRTUAL',
  joinUrl: 'https://8x8.vc/vpaas-magic-cookie-test-app/hamyar-test-room',
  meeting: {
    domain: '8x8.vc',
    appId: 'vpaas-magic-cookie-test-app',
    room: 'hamyar-test-room',
    token: 'signed-jaas-token',
    expiresAt: new Date(Date.now() + 30 * 60 * 1000).toISOString()
  },
  startAt: baseAppointment.startAt,
  endAt: baseAppointment.endAt,
  status: 'CONFIRMED',
  ...overrides
});

describe('AppointmentDetailPage', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
    mockedLoadJitsiExternalApi.mockReset();
    mockedLoadJitsiExternalApi.mockResolvedValue(FakeJitsiMeetExternalAPI as never);
    FakeJitsiMeetExternalAPI.instances = [];
  });

  afterEach(() => {
    cleanup();
    vi.useRealTimers();
    // @ts-expect-error the test environment has no clipboard by default
    delete navigator.clipboard;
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

  it('shows the join action after wallet payment and fetches session data on confirmation', async () => {
    createBackend({ session: jaasSession() });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    await screen.findByTestId('payment-countdown');
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(0);

    fireEvent.click(screen.getByRole('button', { name: 'پرداخت از کیف پول' }));

    expect(await screen.findByText('پرداخت با موفقیت انجام شد و نوبت تأیید شد.')).toBeDefined();
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(1);

    fireEvent.click(await screen.findByTestId('join-meeting-button'));

    await waitFor(() => {
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    });
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(2);
    expect(screen.queryByTestId('session-join-url')).toBeNull();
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

  it('fetches the session on page load for a virtual appointment and maps meeting.room to the meeting entry', async () => {
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      session: jaasSession({ status: 'IN_PROGRESS' })
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    expect(await screen.findByTestId('join-meeting-button')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session');
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(1);
    expect(screen.getByTestId('session-details').textContent).toContain('IN_PROGRESS');
    expect(screen.queryByText(/8x8\.vc/)).toBeNull();
  });

  it('shows persisted session info and no join action when JaaS is disabled (meeting is null)', async () => {
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      session: {
        sessionType: 'VIRTUAL',
        joinUrl: 'https://meet.example.test/room-1',
        meeting: null,
        startAt: baseAppointment.startAt,
        endAt: baseAppointment.endAt,
        status: 'IN_PROGRESS'
      }
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    expect((await screen.findByTestId('session-unavailable')).textContent).toContain(
      'در دسترس نیست'
    );
    expect(screen.getByTestId('session-details').textContent).toContain('IN_PROGRESS');
    expect(screen.queryByTestId('join-meeting-button')).toBeNull();
    expect(screen.queryByText(/meet\.example\.test/)).toBeNull();
    expect(screen.queryByTestId('session-join-url')).toBeNull();
    expect(screen.queryByTestId('manual-join-link')).toBeNull();
    expect(mockedLoadJitsiExternalApi).not.toHaveBeenCalled();
    expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(0);
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(1);
  });

  it('shows the AUTH-012 window notice on page load without exposing a join action', async () => {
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
    expect(screen.queryByTestId('join-meeting-button')).toBeNull();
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
    expect(screen.queryByTestId('join-meeting-button')).toBeNull();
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
    expect(screen.queryByTestId('join-meeting-button')).toBeNull();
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
      session: jaasSession()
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
    fireEvent.click(await screen.findByTestId('join-meeting-button'));
    await waitFor(() => {
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    });
    expect(FakeJitsiMeetExternalAPI.instances[0].options.jwt).toBe('signed-jaas-token');
    fireEvent.click(screen.getByRole('button', { name: 'بازگشت' }));
    expect(onNavigate).toHaveBeenCalledWith('doctor-dashboard');
  });

  it('joins a JaaS meeting with the fresh session token through the IFrame API', async () => {
    const session = jaasSession();
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      session
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    const joinButton = await screen.findByTestId('join-meeting-button');
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(1);

    fireEvent.click(joinButton);

    await waitFor(() => {
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    });
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(2);
    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session');
    expect(mockedLoadJitsiExternalApi).toHaveBeenCalledWith(
      '8x8.vc',
      'vpaas-magic-cookie-test-app'
    );
    const instance = FakeJitsiMeetExternalAPI.instances[0];
    expect(instance.domain).toBe('8x8.vc');
    expect(instance.options.roomName).toBe('vpaas-magic-cookie-test-app/hamyar-test-room');
    expect(instance.options.jwt).toBe('signed-jaas-token');
    expect(instance.options.parentNode).toBe(screen.getByTestId('jaas-meeting-container'));
    expect(screen.queryByTestId('session-join-url')).toBeNull();
    expect(screen.queryByTestId('manual-join-link')).toBeNull();
    expect(screen.queryByRole('link', { name: /ورود به جلسه/ })).toBeNull();
  });

  it('uses authenticated Jitsi entry for both doctor and patient with their own token', async () => {
    const roles = ['DOCTOR', 'PATIENT'] as const;
    for (const role of roles) {
      FakeJitsiMeetExternalAPI.instances = [];
      mockedLoadJitsiExternalApi.mockClear();
      const token = role === 'DOCTOR' ? 'doctor-jaas-token' : 'patient-jaas-token';
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          patient: { id: 42, name: 'سارا محمدی' }
        },
        session: jaasSession({
          meeting: {
            domain: '8x8.vc',
            appId: 'vpaas-magic-cookie-test-app',
            room: 'hamyar-test-room',
            token,
            expiresAt: new Date(Date.now() + 30 * 60 * 1000).toISOString()
          }
        })
      });
      const view = render(
        <AppointmentDetailPage appointmentId={501} role={role} onNavigate={vi.fn()} />
      );

      fireEvent.click(await screen.findByTestId('join-meeting-button'));
      await waitFor(() => {
        expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
      });
      expect(FakeJitsiMeetExternalAPI.instances[0].options.jwt).toBe(token);
      view.unmount();
      cleanup();
    }
  });

  it('does not expose the meeting entry when the page-load meeting has missing authentication data', async () => {
    const session = jaasSession({
      meeting: {
        domain: '8x8.vc',
        appId: 'vpaas-magic-cookie-test-app',
        room: 'hamyar-test-room',
        token: '',
        expiresAt: new Date(Date.now() + 30 * 60 * 1000).toISOString()
      }
    });
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      session
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    expect((await screen.findByTestId('session-unavailable')).textContent).toContain(
      'در دسترس نیست'
    );
    expect(screen.queryByTestId('join-meeting-button')).toBeNull();
    expect(mockedLoadJitsiExternalApi).not.toHaveBeenCalled();
    expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(0);
    expect(screen.queryByTestId('session-join-url')).toBeNull();
    expect(screen.queryByTestId('manual-join-link')).toBeNull();
  });

  it('does not expose the meeting entry for an expired page-load meeting token', async () => {
    const session = jaasSession({
      meeting: {
        domain: '8x8.vc',
        appId: 'vpaas-magic-cookie-test-app',
        room: 'hamyar-test-room',
        token: 'expired-token',
        expiresAt: new Date(Date.now() - 60 * 1000).toISOString()
      }
    });
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      session
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    expect((await screen.findByTestId('session-unavailable')).textContent).toContain(
      'در دسترس نیست'
    );
    expect(screen.queryByTestId('join-meeting-button')).toBeNull();
    expect(mockedLoadJitsiExternalApi).not.toHaveBeenCalled();
    expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(0);
  });

  it('shows the unavailable video service message when the session endpoint has no meeting', async () => {
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      session: {
        sessionType: 'VIRTUAL',
        joinUrl: null,
        meeting: null,
        startAt: baseAppointment.startAt,
        endAt: baseAppointment.endAt,
        status: 'IN_PROGRESS'
      }
    });
    render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

    expect((await screen.findByTestId('session-unavailable')).textContent).toContain(
      'در دسترس نیست'
    );
    expect(screen.queryByTestId('join-meeting-button')).toBeNull();
    expect(mockedLoadJitsiExternalApi).not.toHaveBeenCalled();
    expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(0);
    expect(screen.queryByTestId('session-join-url')).toBeNull();
    expect(screen.queryByTestId('manual-join-link')).toBeNull();
  });

  it('uses the fresh token from the Join request instead of the page-load token', async () => {
    const expiresAt = new Date(Date.now() + 30 * 60 * 1000).toISOString();
    const createSession = (token: string) =>
      jaasSession({
        meeting: {
          domain: '8x8.vc',
          appId: 'vpaas-magic-cookie-test-app',
          room: 'hamyar-test-room',
          token,
          expiresAt
        }
      });
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      sessionResponses: [createSession('page-load-token'), createSession('fresh-join-token')]
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    const joinButton = await screen.findByTestId('join-meeting-button');
    expect(mockedLoadJitsiExternalApi).not.toHaveBeenCalled();
    fireEvent.click(joinButton);

    await waitFor(() => {
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    });
    expect(FakeJitsiMeetExternalAPI.instances[0].options.jwt).toBe('fresh-join-token');
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(2);
  });

  it('uses the fresh room from the Join response', async () => {
    const expiresAt = new Date(Date.now() + 30 * 60 * 1000).toISOString();
    const createSession = (room: string) =>
      jaasSession({
        meeting: {
          domain: '8x8.vc',
          appId: 'vpaas-magic-cookie-test-app',
          room,
          token: 'signed-jaas-token',
          expiresAt
        }
      });
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      sessionResponses: [createSession('hamyar-page-room'), createSession('hamyar-fresh-room')]
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    fireEvent.click(await screen.findByTestId('join-meeting-button'));

    await waitFor(() => {
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    });
    expect(FakeJitsiMeetExternalAPI.instances[0].options.roomName).toBe(
      'vpaas-magic-cookie-test-app/hamyar-fresh-room'
    );
  });

  it('does not initialize JaaS with the page-load token when the fresh Join request fails', async () => {
    const options: BackendOptions = {
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      session: jaasSession()
    };
    createBackend(options);
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    const joinButton = await screen.findByTestId('join-meeting-button');
    options.sessionError = { status: 500, code: 'SRV-001', message: 'خطای سرور در دریافت جلسه' };
    fireEvent.click(joinButton);

    expect((await screen.findByTestId('session-error')).textContent).toContain(
      'خطای سرور در دریافت جلسه'
    );
    expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(0);
    expect(mockedLoadJitsiExternalApi).not.toHaveBeenCalled();
    expect(screen.queryByTestId('jaas-meeting')).toBeNull();
  });

  it('does not initialize JaaS when the fresh Join response has meeting null', async () => {
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      sessionResponses: [
        jaasSession(),
        jaasSession({ joinUrl: null, meeting: null })
      ]
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    fireEvent.click(await screen.findByTestId('join-meeting-button'));

    expect((await screen.findByTestId('join-error')).textContent).toContain('در دسترس نیست');
    expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(0);
    expect(mockedLoadJitsiExternalApi).not.toHaveBeenCalled();
    expect(screen.queryByTestId('jaas-meeting')).toBeNull();
  });

  it('does not initialize JaaS when the fresh Join response has an expired token', async () => {
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      sessionResponses: [
        jaasSession(),
        jaasSession({
          meeting: {
            domain: '8x8.vc',
            appId: 'vpaas-magic-cookie-test-app',
            room: 'hamyar-test-room',
            token: 'expired-fresh-token',
            expiresAt: new Date(Date.now() - 60 * 1000).toISOString()
          }
        })
      ]
    });
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    fireEvent.click(await screen.findByTestId('join-meeting-button'));

    expect((await screen.findByTestId('join-error')).textContent).toContain('اعتبار');
    expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(0);
    expect(mockedLoadJitsiExternalApi).not.toHaveBeenCalled();
    expect(screen.queryByTestId('jaas-meeting')).toBeNull();
  });

  it('does not initialize JaaS when the fresh Join meeting has missing or invalid fields', async () => {
    const validMeeting = {
      domain: '8x8.vc',
      appId: 'vpaas-magic-cookie-test-app',
      room: 'hamyar-test-room',
      token: 'fresh-join-token',
      expiresAt: new Date(Date.now() + 30 * 60 * 1000).toISOString()
    };
    const invalidMeetings = [
      { ...validMeeting, domain: '' },
      { ...validMeeting, appId: '' },
      { ...validMeeting, room: '' },
      { ...validMeeting, token: '' },
      { ...validMeeting, expiresAt: 'not-a-date' }
    ];
    for (const meeting of invalidMeetings) {
      createBackend({
        appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
        sessionResponses: [jaasSession(), jaasSession({ meeting })]
      });
      const view = render(
        <AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />
      );

      fireEvent.click(await screen.findByTestId('join-meeting-button'));

      expect((await screen.findByTestId('join-error')).textContent).toContain('دوباره تلاش کنید');
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(0);
      expect(mockedLoadJitsiExternalApi).not.toHaveBeenCalled();
      expect(screen.queryByTestId('jaas-meeting')).toBeNull();
      view.unmount();
      cleanup();
      mockedLoadJitsiExternalApi.mockClear();
    }
  });

  it('does not initialize JaaS when the fresh Join request settles after unmount', async () => {
    let releaseSession!: () => void;
    const sessionGate = new Promise<void>((resolve) => {
      releaseSession = resolve;
    });
    const options: BackendOptions = {
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      session: jaasSession()
    };
    createBackend(options);
    const view = render(
      <AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />
    );

    const joinButton = await screen.findByTestId('join-meeting-button');
    options.sessionGate = sessionGate;
    fireEvent.click(joinButton);
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(2);
    view.unmount();

    await act(async () => {
      releaseSession();
    });
    await flushAsync();

    expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(0);
    expect(mockedLoadJitsiExternalApi).not.toHaveBeenCalled();
  });

  it('disposes the Jitsi instance and removes its listener when leaving the meeting', async () => {
    createBackend({
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      session: jaasSession()
    });
    render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

    fireEvent.click(await screen.findByTestId('join-meeting-button'));
    await waitFor(() => {
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    });
    const instance = FakeJitsiMeetExternalAPI.instances[0];
    expect(instance.listeners.get('readyToClose')).toHaveLength(1);

    fireEvent.click(screen.getByTestId('leave-meeting-button'));

    await waitFor(() => {
      expect(instance.disposed).toBe(true);
    });
    expect(
      instance.removedListeners.some((entry) => entry.event === 'readyToClose')
    ).toBe(true);
    expect(screen.queryByTestId('jaas-meeting')).toBeNull();
  });

  it('does not create duplicate session requests or Jitsi instances on repeated Join clicks', async () => {
    let releaseSession!: () => void;
    const sessionGate = new Promise<void>((resolve) => {
      releaseSession = resolve;
    });
    const options: BackendOptions = {
      appointment: { status: 'CONFIRMED', paymentExpiresAt: null },
      session: jaasSession()
    };
    createBackend(options);
    render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

    const joinButton = await screen.findByTestId('join-meeting-button');
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(1);

    options.sessionGate = sessionGate;
    fireEvent.click(joinButton);
    fireEvent.click(joinButton);
    fireEvent.click(joinButton);

    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(2);

    await act(async () => {
      releaseSession();
    });

    await waitFor(() => {
      expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    });
    expect(await screen.findByTestId('jaas-meeting')).toBeDefined();
    expect(FakeJitsiMeetExternalAPI.instances).toHaveLength(1);
    expect(mockedLoadJitsiExternalApi).toHaveBeenCalledTimes(1);
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
    ).toHaveLength(2);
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

  describe('FallbackLinkSection integration', () => {
    const fallbackUrl = 'https://meet.google.com/abc-defg-hij';
    const futureEndAt = () => new Date(Date.now() + 2 * 60 * 60 * 1000).toISOString();
    const storedFallbackLink = (appointmentId = 501) => ({
      appointmentId,
      url: fallbackUrl,
      expiresAt: new Date(Date.now() + 3 * 60 * 60 * 1000).toISOString()
    });
    const fallbackCalls = () =>
      mockedApiRequest.mock.calls.filter(([url]) => String(url).includes('/fallback-link'));
    const fallbackPutCalls = () =>
      mockedApiRequest.mock.calls.filter((call) => {
        const init = call[1] as { method?: string } | undefined;
        return String(call[0]).includes('/fallback-link') && init?.method === 'PUT';
      });

    it.each(['PENDING', 'CONFIRMED', 'COMPLETED'])(
      'renders the fallback section for a doctor viewing a virtual %s appointment',
      async (status) => {
        createBackend({
          appointment: { status, paymentExpiresAt: null, endAt: futureEndAt() }
        });
        render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

        expect(await screen.findByTestId('fallback-link-card')).toBeDefined();
        expect(await screen.findByTestId('fallback-link-empty')).toBeDefined();
        expect(fallbackCalls()).toEqual([
          expect.arrayContaining(['/appointments/501/session/fallback-link'])
        ]);
      }
    );

    it.each(['PENDING_PAYMENT', 'CANCELLED', 'EXPIRED', 'NO_SHOW'])(
      'does not render the fallback section for a doctor viewing a virtual %s appointment',
      async (status) => {
        createBackend({ appointment: { status, paymentExpiresAt: null } });
        render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

        expect(await screen.findByTestId('appointment-status')).toBeDefined();
        await flushAsync();
        expect(screen.queryByTestId('fallback-link-card')).toBeNull();
        expect(fallbackCalls()).toHaveLength(0);
      }
    );

    it('does not render the fallback section for an in-person appointment', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          sessionType: 'IN_PERSON',
          paymentExpiresAt: null,
          endAt: futureEndAt()
        }
      });
      render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

      expect(await screen.findByTestId('appointment-status')).toBeDefined();
      await flushAsync();
      expect(screen.queryByTestId('fallback-link-card')).toBeNull();
      expect(fallbackCalls()).toHaveLength(0);
    });

    it('does not render the fallback section for an admin user', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        }
      });
      render(<AppointmentDetailPage appointmentId={501} role="ADMIN" onNavigate={vi.fn()} />);

      expect(await screen.findByTestId('appointment-status')).toBeDefined();
      await flushAsync();
      expect(screen.queryByTestId('fallback-link-card')).toBeNull();
      expect(fallbackCalls()).toHaveLength(0);
      expect(fallbackPutCalls()).toHaveLength(0);
    });

    it.each(['PENDING', 'CONFIRMED', 'COMPLETED'])(
      'renders the fallback section for a patient viewing a virtual %s appointment',
      async (status) => {
        createBackend({
          appointment: {
            status,
            paymentExpiresAt: null,
            endAt: futureEndAt(),
            patient: { id: 42, name: 'سارا محمدی' }
          }
        });
        render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

        expect(await screen.findByTestId('fallback-link-card')).toBeDefined();
        expect(await screen.findByTestId('fallback-link-empty')).toBeDefined();
        expect(screen.queryByTestId('fallback-link-form')).toBeNull();
        expect(fallbackCalls()).toEqual([
          expect.arrayContaining(['/appointments/501/session/fallback-link'])
        ]);
        expect(fallbackPutCalls()).toHaveLength(0);
      }
    );

    it.each(['PENDING_PAYMENT', 'CANCELLED', 'EXPIRED', 'NO_SHOW'])(
      'does not render the fallback section for a patient viewing a virtual %s appointment',
      async (status) => {
        createBackend({ appointment: { status, paymentExpiresAt: null } });
        render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

        expect(await screen.findByTestId('appointment-status')).toBeDefined();
        await flushAsync();
        expect(screen.queryByTestId('fallback-link-card')).toBeNull();
        expect(fallbackCalls()).toHaveLength(0);
      }
    );

    it('does not render the fallback section for a patient viewing an in-person appointment', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          sessionType: 'IN_PERSON',
          paymentExpiresAt: null,
          endAt: futureEndAt()
        }
      });
      render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

      expect(await screen.findByTestId('appointment-status')).toBeDefined();
      await flushAsync();
      expect(screen.queryByTestId('fallback-link-card')).toBeNull();
      expect(fallbackCalls()).toHaveLength(0);
    });

    it('lets a patient view, copy and open a stored fallback link without a submission form', async () => {
      const writeText = vi.fn(async () => undefined);
      withClipboard(writeText);
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        session: jaasSession(),
        fallbackLink: storedFallbackLink()
      });
      render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

      expect((await screen.findByTestId('fallback-link-url')).textContent).toBe(fallbackUrl);
      expect(screen.getByText(/معتبر تا/)).toBeDefined();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.queryByTestId('fallback-link-input')).toBeNull();
      expect(screen.queryByTestId('fallback-link-submit')).toBeNull();
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session/fallback-link');
      expect(fallbackPutCalls()).toHaveLength(0);

      fireEvent.click(screen.getByTestId('fallback-link-copy'));
      expect(await screen.findByText('لینک کپی شد.')).toBeDefined();
      expect(writeText).toHaveBeenCalledWith(fallbackUrl);

      const open = screen.getByTestId('fallback-link-open') as HTMLAnchorElement;
      expect(open.getAttribute('href')).toBe(fallbackUrl);
      expect(open.getAttribute('target')).toBe('_blank');
      expect(open.getAttribute('rel')).toContain('noopener');
      expect(open.getAttribute('rel')).toContain('noreferrer');
      expect(fallbackPutCalls()).toHaveLength(0);
    });

    it('shows the patient no-link message without a form and without a PUT request', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        session: jaasSession()
      });
      render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

      expect(await screen.findByTestId('fallback-link-empty')).toBeDefined();
      expect(
        screen.getByText('لینک جلسه جایگزینی برای این نوبت ثبت نشده است.')
      ).toBeDefined();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.queryByTestId('fallback-link-submit')).toBeNull();
      expect(fallbackPutCalls()).toHaveLength(0);
      expect(screen.getByTestId('appointment-id')).toBeDefined();
      expect(screen.getByTestId('appointment-status').textContent).toBe('تأییدشده');
      expect(await screen.findByTestId('join-meeting-button')).toBeDefined();
    });

    it('lets a patient view a stored fallback link on a completed virtual appointment in read-only mode', async () => {
      createBackend({
        appointment: {
          status: 'COMPLETED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        fallbackLink: storedFallbackLink()
      });
      render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

      expect((await screen.findByTestId('fallback-link-url')).textContent).toBe(fallbackUrl);
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.getByText(/معتبر تا/)).toBeDefined();
      expect((screen.getByTestId('fallback-link-copy') as HTMLButtonElement).disabled).toBe(false);
      const open = screen.getByTestId('fallback-link-open') as HTMLAnchorElement;
      expect(open.getAttribute('href')).toBe(fallbackUrl);
      expect(fallbackPutCalls()).toHaveLength(0);
      expect(await screen.findByText('ثبت نظر و امتیاز')).toBeDefined();
    });

    it('shows a stored fallback link beside a valid JaaS session for a patient', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        session: jaasSession(),
        fallbackLink: storedFallbackLink()
      });
      render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

      expect(await screen.findByTestId('join-meeting-button')).toBeDefined();
      expect((await screen.findByTestId('fallback-link-url')).textContent).toBe(fallbackUrl);
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.queryByTestId('session-error')).toBeNull();
      expect(fallbackPutCalls()).toHaveLength(0);
    });

    it('keeps the patient JaaS session working when the fallback link endpoint returns no link', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        session: jaasSession()
      });
      render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

      expect(await screen.findByTestId('join-meeting-button')).toBeDefined();
      expect((await screen.findByTestId('session-details')).textContent).toContain('CONFIRMED');
      expect(await screen.findByTestId('fallback-link-empty')).toBeDefined();
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session');
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session/fallback-link');
      expect(screen.queryByTestId('fallback-link-error')).toBeNull();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.queryByTestId('session-error')).toBeNull();
    });

    it('keeps the patient appointment and JaaS session when the fallback link request fails', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        session: jaasSession(),
        fallbackError: {
          status: 500,
          code: 'SRV-001',
          message: 'خطای سرور در دریافت لینک جایگزین'
        }
      });
      render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

      expect((await screen.findByTestId('appointment-status')).textContent).toBe('تأییدشده');
      expect((await screen.findByTestId('fallback-link-error')).textContent).toContain(
        'خطای سرور در دریافت لینک جایگزین'
      );
      expect(screen.getByTestId('appointment-id')).toBeDefined();
      expect((await screen.findByTestId('session-details')).textContent).toContain('CONFIRMED');
      expect(screen.getByTestId('join-meeting-button')).toBeDefined();
      expect(screen.queryByText('خطا در دریافت جزئیات نوبت.')).toBeNull();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
    });

    it('renders the fallback section for a patient when the JaaS session request fails', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        sessionError: { status: 500, code: 'SRV-001', message: 'خطای سرور در دریافت جلسه' }
      });
      render(<AppointmentDetailPage appointmentId={501} role="PATIENT" onNavigate={vi.fn()} />);

      expect((await screen.findByTestId('session-error')).textContent).toContain(
        'خطای سرور در دریافت جلسه'
      );
      expect(await screen.findByTestId('fallback-link-empty')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.queryByTestId('fallback-link-error')).toBeNull();
    });

    it('lets a doctor view a stored fallback link on a completed virtual appointment in read-only mode', async () => {
      createBackend({
        appointment: { status: 'COMPLETED', paymentExpiresAt: null, endAt: futureEndAt() },
        fallbackLink: storedFallbackLink()
      });
      render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

      expect((await screen.findByTestId('fallback-link-url')).textContent).toBe(fallbackUrl);
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.getByText(/معتبر تا/)).toBeDefined();
      expect((screen.getByTestId('fallback-link-copy') as HTMLButtonElement).disabled).toBe(false);
      const open = screen.getByTestId('fallback-link-open') as HTMLAnchorElement;
      expect(open.getAttribute('href')).toBe(fallbackUrl);
      expect(
        mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/session'))
      ).toHaveLength(0);
    });

    it('submits a Google Meet fallback link for the doctor and shows the stored value', async () => {
      const state = createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        session: jaasSession()
      });
      render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

      expect(await screen.findByTestId('fallback-link-form')).toBeDefined();
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session/fallback-link');

      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: fallbackUrl }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));

      await waitFor(() => {
        expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session/fallback-link', {
          method: 'PUT',
          body: { url: fallbackUrl }
        });
      });
      expect((await screen.findByTestId('fallback-link-url')).textContent).toBe(fallbackUrl);
      expect(await screen.findByText('لینک جلسه جایگزین ثبت شد.')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(state.fallbackLink?.url).toBe(fallbackUrl);
      expect(
        mockedApiRequest.mock.calls.filter(([url]) => String(url).startsWith('/payments/'))
      ).toHaveLength(0);
      expect(
        mockedApiRequest.mock.calls.filter(([url]) => String(url).startsWith('/wallet'))
      ).toHaveLength(0);
      expect(
        mockedApiRequest.mock.calls.filter(([url]) => String(url).endsWith('/cancel'))
      ).toHaveLength(0);
      expect(state.getCount).toBe(1);
      expect(
        mockedApiRequest.mock.calls.filter(([url]) => url === '/appointments/501/session')
      ).toHaveLength(1);
    });

    it('keeps the JaaS session working when the fallback link endpoint returns no link', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        session: jaasSession()
      });
      render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

      expect(await screen.findByTestId('join-meeting-button')).toBeDefined();
      expect((await screen.findByTestId('session-details')).textContent).toContain('CONFIRMED');
      expect(await screen.findByTestId('fallback-link-empty')).toBeDefined();
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session');
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session/fallback-link');
      expect(screen.queryByTestId('fallback-link-error')).toBeNull();
      expect(screen.queryByTestId('session-error')).toBeNull();
    });

    it('shows the stored fallback link beside a valid JaaS session', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        session: jaasSession(),
        fallbackLink: storedFallbackLink()
      });
      render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

      expect(await screen.findByTestId('join-meeting-button')).toBeDefined();
      expect((await screen.findByTestId('fallback-link-url')).textContent).toBe(fallbackUrl);
      expect(screen.queryByTestId('fallback-link-form')).toBeNull();
      expect(screen.queryByTestId('session-error')).toBeNull();
    });

    it('renders the fallback section when the JaaS session request fails', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        sessionError: { status: 500, code: 'SRV-001', message: 'خطای سرور در دریافت جلسه' }
      });
      render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

      expect((await screen.findByTestId('session-error')).textContent).toContain(
        'خطای سرور در دریافت جلسه'
      );
      expect(await screen.findByTestId('fallback-link-form')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-error')).toBeNull();
    });

    it('keeps the page appointment state when the fallback link request fails', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        session: jaasSession(),
        fallbackError: {
          status: 500,
          code: 'SRV-001',
          message: 'خطای سرور در دریافت لینک جایگزین'
        }
      });
      render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

      expect((await screen.findByTestId('appointment-status')).textContent).toBe('تأییدشده');
      expect((await screen.findByTestId('fallback-link-error')).textContent).toContain(
        'خطای سرور در دریافت لینک جایگزین'
      );
      expect(screen.getByTestId('appointment-id')).toBeDefined();
      expect((await screen.findByTestId('session-details')).textContent).toContain('CONFIRMED');
      expect(screen.queryByText('خطا در دریافت جزئیات نوبت.')).toBeNull();
    });

    it('shows a fallback submission error without changing the appointment state', async () => {
      createBackend({
        appointment: {
          status: 'CONFIRMED',
          paymentExpiresAt: null,
          endAt: futureEndAt(),
          patient: { id: 42, name: 'سارا محمدی' }
        },
        fallbackPutError: {
          status: 422,
          code: 'BIZ-010',
          message: 'مهلت ثبت لینک جایگزین این نوبت گذشته است'
        }
      });
      render(<AppointmentDetailPage appointmentId={501} role="DOCTOR" onNavigate={vi.fn()} />);

      expect(await screen.findByTestId('fallback-link-form')).toBeDefined();
      fireEvent.change(screen.getByTestId('fallback-link-input'), {
        target: { value: fallbackUrl }
      });
      fireEvent.click(screen.getByTestId('fallback-link-submit'));

      expect(await screen.findByTestId('fallback-link-submit-error')).toBeDefined();
      expect(screen.getByText('مهلت ثبت لینک جایگزین این نوبت گذشته است')).toBeDefined();
      expect(screen.getByTestId('appointment-status').textContent).toBe('تأییدشده');
      expect(screen.getByTestId('appointment-id')).toBeDefined();
      expect(screen.queryByTestId('fallback-link-url')).toBeNull();
    });
  });
});
