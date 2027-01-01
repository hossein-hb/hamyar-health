import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup, within } from '@testing-library/react';
import WalletPage from './WalletPage';
import { apiRequest } from '../../services/apiClient';
import { formatToman } from '../tickets/ticketLabels';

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
  return { API_BASE_URL: '/api', apiRequest: vi.fn(), ApiError };
});

const mockedApiRequest = vi.mocked(apiRequest);

const wallet = {
  id: 1,
  balance: '500000.00',
  currency: 'IRT',
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-16T10:00:00Z'
};

const transaction = {
  id: 90,
  type: 'CREDIT' as const,
  amount: '200000.00',
  balanceAfter: '500000.00',
  referenceType: 'PAYMENT',
  referenceId: 51,
  description: 'شارژ کیف پول',
  createdAt: '2026-12-16T09:00:00Z'
};

describe('WalletPage', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
    vi.unstubAllGlobals();
  });

  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
  });

  it('shows the wallet balance and recent transactions from the backend', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/wallet') return wallet as never;
      if (url.startsWith('/wallet/transactions')) {
        return {
          content: [transaction],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1
        } as never;
      }
      return {} as never;
    });

    render(<WalletPage />);

    expect(await screen.findByTestId('wallet-balance')).toBeDefined();
    expect(screen.getByTestId('wallet-balance').textContent).toBe(formatToman(500000));
    expect(screen.getAllByText('شارژ کیف پول').length).toBeGreaterThan(0);
    expect(screen.getByText(new RegExp(formatToman(200000)))).toBeDefined();
    expect(screen.getByText(/موجودی پس از تراکنش/)).toBeDefined();
  });

  it('tops up using the existing top-up API, follows the returned URL and refreshes data', async () => {
    let balance = 100000;
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string; body?: unknown }) => {
      if (url === '/wallet') {
        return { ...wallet, balance: `${balance}.00` } as never;
      }
      if (url.startsWith('/wallet/transactions')) {
        return { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } as never;
      }
      if (url === '/wallet/topup' && options?.method === 'POST') {
        balance = 400000;
        return {
          paymentId: 77,
          status: 'PENDING',
          amount: '300000.00',
          currency: 'IRT',
          gatewayUrl: 'http://localhost:8080/payments/callback?paymentId=77&authority=a&success=true'
        } as never;
      }
      if (url === '/payments/77') {
        return {
          id: 77,
          status: 'APPROVED',
          purpose: 'WALLET_TOP_UP',
          amount: '300000.00',
          currency: 'IRT'
        } as never;
      }
      return {} as never;
    });
    const fetchMock = vi.fn().mockResolvedValue({ ok: true });
    vi.stubGlobal('fetch', fetchMock);

    render(<WalletPage />);
    expect((await screen.findByTestId('wallet-balance')).textContent).toBe(formatToman(100000));

    fireEvent.change(screen.getByLabelText('مبلغ شارژ (تومان)'), { target: { value: '۳۰۰۰۰۰' } });
    fireEvent.click(screen.getByRole('button', { name: 'شارژ کیف پول' }));

    expect(await screen.findByText('کیف پول با موفقیت شارژ شد.')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledWith('/wallet/topup', {
      method: 'POST',
      body: { amount: 300000, description: 'شارژ کیف پول' }
    });
    expect(fetchMock).toHaveBeenCalledWith(
      'http://localhost:8080/payments/callback?paymentId=77&authority=a&success=true',
      { credentials: 'include' }
    );
    await waitFor(() => {
      expect(screen.getByTestId('wallet-balance').textContent).toBe(formatToman(400000));
    });
    expect(mockedApiRequest).toHaveBeenCalledWith('/payments/77');
  });

  it('does not show top-up success when the callback is acknowledged but the payment is not approved', async () => {
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url === '/wallet') return { ...wallet, balance: '100000.00' } as never;
      if (url.startsWith('/wallet/transactions')) {
        return { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } as never;
      }
      if (url === '/wallet/topup' && options?.method === 'POST') {
        return {
          paymentId: 78,
          status: 'PENDING',
          amount: '300000.00',
          currency: 'IRT',
          gatewayUrl: 'http://localhost:8080/payments/callback?paymentId=78&authority=a&success=true'
        } as never;
      }
      if (url === '/payments/78') {
        return { id: 78, status: 'PENDING', purpose: 'WALLET_TOP_UP' } as never;
      }
      return {} as never;
    });
    const fetchMock = vi.fn().mockResolvedValue({ ok: true });
    vi.stubGlobal('fetch', fetchMock);

    render(<WalletPage />);
    await screen.findByTestId('wallet-balance');
    fireEvent.change(screen.getByLabelText('مبلغ شارژ (تومان)'), { target: { value: '300000' } });
    fireEvent.click(screen.getByRole('button', { name: 'شارژ کیف پول' }));

    expect(
      await screen.findByText('شارژ کیف پول توسط سرور تأیید نشد. لطفاً وضعیت کیف پول را دوباره بررسی کنید.')
    ).toBeDefined();
    expect(screen.queryByText('کیف پول با موفقیت شارژ شد.')).toBeNull();
    expect(screen.getByTestId('wallet-balance').textContent).toBe(formatToman(100000));
  });

  it('rejects a gateway URL on another host without sending credentials', async () => {
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url === '/wallet') return { ...wallet, balance: '100000.00' } as never;
      if (url.startsWith('/wallet/transactions')) {
        return { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } as never;
      }
      if (url === '/wallet/topup' && options?.method === 'POST') {
        return {
          paymentId: 79,
          status: 'PENDING',
          amount: '300000.00',
          currency: 'IRT',
          gatewayUrl: 'https://evil.example/payments/callback?paymentId=79&success=true'
        } as never;
      }
      return {} as never;
    });
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);

    render(<WalletPage />);
    await screen.findByTestId('wallet-balance');
    fireEvent.change(screen.getByLabelText('مبلغ شارژ (تومان)'), { target: { value: '300000' } });
    fireEvent.click(screen.getByRole('button', { name: 'شارژ کیف پول' }));

    expect(await screen.findByText('نشانی تکمیل شارژ با این سامانه سازگار نیست.')).toBeDefined();
    expect(fetchMock).not.toHaveBeenCalled();
    expect(screen.queryByText('کیف پول با موفقیت شارژ شد.')).toBeNull();
  });

  it('validates the top-up amount and does not submit an invalid value', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/wallet') return wallet as never;
      if (url.startsWith('/wallet/transactions')) {
        return { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } as never;
      }
      return {} as never;
    });

    render(<WalletPage />);
    await screen.findByTestId('wallet-balance');

    fireEvent.change(screen.getByLabelText('مبلغ شارژ (تومان)'), { target: { value: '-100' } });
    fireEvent.click(screen.getByRole('button', { name: 'شارژ کیف پول' }));

    expect(await screen.findByText('مبلغ شارژ باید عدد صحیح تومان باشد.')).toBeDefined();
    expect(mockedApiRequest).not.toHaveBeenCalledWith(
      '/wallet/topup',
      expect.anything()
    );
  });

  it('shows pending cancellation refunds separately from the penalty and only marks completed refunds', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/wallet') return wallet as never;
      if (url.startsWith('/wallet/transactions')) {
        return { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } as never;
      }
      if (url.startsWith('/payments/me/transactions')) {
        return {
          content: [
            {
              entryType: 'APPOINTMENT_PAYMENT',
              id: 51,
              paymentId: 51,
              appointmentId: 501,
              amount: '28000.00',
              capturedAmount: '28000.00',
              currency: 'IRT',
              status: 'APPROVED',
              doctorAllocationAmount: '25000.00',
              hamyarCommissionAmount: '3000.00',
              commissionRate: '12.00',
              createdAt: '2026-12-29T10:00:00Z'
            },
            {
              entryType: 'APPOINTMENT_REFUND',
              id: 71,
              paymentId: 51,
              appointmentId: 501,
              refundId: 71,
              amount: '25200.00',
              capturedAmount: '28000.00',
              currency: 'IRT',
              status: 'PENDING',
              statusMessage: 'بازپرداخت در صف پردازش قرار دارد.',
              refundDestination: 'GATEWAY',
              cancellationPenaltyAmount: '2800.00',
              doctorAllocationAmount: '25000.00',
              hamyarCommissionAmount: '3000.00',
              createdAt: '2026-12-29T10:05:00Z'
            }
          ],
          page: 0,
          size: 20,
          totalElements: 2,
          totalPages: 1
        } as never;
      }
      return {} as never;
    });

    render(<WalletPage />);

    expect(await screen.findByText(/تراکنش‌های نوبت و بازپرداخت/)).toBeDefined();
    expect(screen.getByTestId('financial-entry-APPOINTMENT_PAYMENT-51').textContent).toContain(
      formatToman(28000)
    );
    expect(screen.getByTestId('financial-entry-APPOINTMENT_PAYMENT-51').textContent).toContain(
      'سهم خالص پزشک'
    );
    const refundEntry = screen.getByTestId('financial-entry-APPOINTMENT_REFUND-71');
    expect(refundEntry.textContent).toContain(formatToman(25200));
    expect(refundEntry.textContent).toContain('در انتظار تکمیل');
    expect(refundEntry.textContent).toContain('مقصد بازپرداخت: درگاه بانکی');
    expect(refundEntry.textContent).toContain('جریمه لغو (نگه‌داشته‌شده)');
    expect(refundEntry.textContent).toContain(formatToman(2800));
    expect(refundEntry.textContent).not.toContain('وضعیت بازپرداخت: تکمیل‌شده');
  });

  it('marks a completed wallet refund with its wallet destination', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/wallet') return wallet as never;
      if (url.startsWith('/wallet/transactions')) {
        return { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } as never;
      }
      if (url.startsWith('/payments/me/transactions')) {
        return {
          content: [
            {
              entryType: 'APPOINTMENT_REFUND',
              id: 72,
              paymentId: 52,
              appointmentId: 502,
              refundId: 72,
              amount: '25200.00',
              currency: 'IRT',
              status: 'SUCCEEDED',
              refundDestination: 'WALLET',
              cancellationPenaltyAmount: '2800.00',
              createdAt: '2026-12-29T10:05:00Z',
              completedAt: '2026-12-29T10:06:00Z'
            }
          ]
        } as never;
      }
      return {} as never;
    });

    render(<WalletPage />);

    const refundEntry = await screen.findByTestId('financial-entry-APPOINTMENT_REFUND-72');
    expect(refundEntry.textContent).toContain('وضعیت بازپرداخت: تکمیل‌شده');
    expect(refundEntry.textContent).toContain('مقصد بازپرداخت: کیف پول');
  });

  it('renders both pagers and requests the next page of each list independently', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/wallet') return wallet as never;
      if (url === '/wallet/transactions?page=0&size=20') {
        return {
          content: [transaction],
          page: 0,
          size: 20,
          totalElements: 25,
          totalPages: 2
        } as never;
      }
      if (url === '/wallet/transactions?page=1&size=20') {
        return {
          content: [{ ...transaction, id: 91, description: 'تراکنش صفحه دوم' }],
          page: 1,
          size: 20,
          totalElements: 25,
          totalPages: 2
        } as never;
      }
      if (url === '/payments/me/transactions?page=0&size=20') {
        return {
          content: [],
          page: 0,
          size: 20,
          totalElements: 25,
          totalPages: 2
        } as never;
      }
      if (url === '/payments/me/transactions?page=1&size=20') {
        return {
          content: [],
          page: 1,
          size: 20,
          totalElements: 25,
          totalPages: 2
        } as never;
      }
      return {} as never;
    });

    render(<WalletPage />);

    expect(
      await screen.findByRole('navigation', { name: 'صفحه‌بندی تراکنش‌های کیف پول' })
    ).toBeDefined();
    expect(
      screen.getByRole('navigation', { name: 'صفحه‌بندی تراکنش‌های نوبت و بازپرداخت' })
    ).toBeDefined();

    const walletPager = screen.getByRole('navigation', {
      name: 'صفحه‌بندی تراکنش‌های کیف پول'
    });
    fireEvent.click(within(walletPager).getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/wallet/transactions?page=1&size=20');
    });
    expect(await screen.findByText('تراکنش صفحه دوم')).toBeDefined();

    const historyPager = screen.getByRole('navigation', {
      name: 'صفحه‌بندی تراکنش‌های نوبت و بازپرداخت'
    });
    fireEvent.click(within(historyPager).getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith(
        '/payments/me/transactions?page=1&size=20'
      );
    });
  });

  it('keeps the current transactions page after a top-up', async () => {
    let balance = 100000;
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url === '/wallet') return { ...wallet, balance: `${balance}.00` } as never;
      if (url === '/wallet/transactions?page=0&size=20') {
        return {
          content: [transaction],
          page: 0,
          size: 20,
          totalElements: 25,
          totalPages: 2
        } as never;
      }
      if (url === '/wallet/transactions?page=1&size=20') {
        return {
          content: [{ ...transaction, id: 91, description: 'تراکنش صفحه دوم' }],
          page: 1,
          size: 20,
          totalElements: 25,
          totalPages: 2
        } as never;
      }
      if (url.startsWith('/payments/me/transactions')) {
        return { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } as never;
      }
      if (url === '/wallet/topup' && options?.method === 'POST') {
        balance = 400000;
        return {
          paymentId: 77,
          status: 'PENDING',
          amount: '300000.00',
          currency: 'IRT',
          gatewayUrl: 'http://localhost:8080/payments/callback?paymentId=77&authority=a&success=true'
        } as never;
      }
      if (url === '/payments/77') {
        return {
          id: 77,
          status: 'APPROVED',
          purpose: 'WALLET_TOP_UP',
          amount: '300000.00',
          currency: 'IRT'
        } as never;
      }
      return {} as never;
    });
    const fetchMock = vi.fn().mockResolvedValue({ ok: true });
    vi.stubGlobal('fetch', fetchMock);

    render(<WalletPage />);
    const walletPager = await screen.findByRole('navigation', {
      name: 'صفحه‌بندی تراکنش‌های کیف پول'
    });
    fireEvent.click(within(walletPager).getByRole('button', { name: /صفحه بعد/ }));
    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/wallet/transactions?page=1&size=20');
    });
    expect(await screen.findByText('تراکنش صفحه دوم')).toBeDefined();

    const pageOneCallsBefore = mockedApiRequest.mock.calls.filter(
      ([url]) => url === '/wallet/transactions?page=1&size=20'
    ).length;
    const pageZeroCallsBefore = mockedApiRequest.mock.calls.filter(
      ([url]) => url === '/wallet/transactions?page=0&size=20'
    ).length;

    fireEvent.change(screen.getByLabelText('مبلغ شارژ (تومان)'), { target: { value: '300000' } });
    fireEvent.click(screen.getByRole('button', { name: 'شارژ کیف پول' }));

    expect(await screen.findByText('کیف پول با موفقیت شارژ شد.')).toBeDefined();
    await waitFor(() => {
      const pageOneCallsAfter = mockedApiRequest.mock.calls.filter(
        ([url]) => url === '/wallet/transactions?page=1&size=20'
      ).length;
      expect(pageOneCallsAfter).toBeGreaterThan(pageOneCallsBefore);
    });
    const pageZeroCallsAfter = mockedApiRequest.mock.calls.filter(
      ([url]) => url === '/wallet/transactions?page=0&size=20'
    ).length;
    expect(pageZeroCallsAfter).toBe(pageZeroCallsBefore);
  });

  it('hides the history pager when the history request fails', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/wallet') return wallet as never;
      if (url.startsWith('/wallet/transactions')) {
        return {
          content: [transaction],
          page: 0,
          size: 20,
          totalElements: 25,
          totalPages: 2
        } as never;
      }
      if (url.startsWith('/payments/me/transactions')) {
        return Promise.reject({ status: 500, message: 'خطا' });
      }
      return {} as never;
    });

    render(<WalletPage />);

    expect(
      await screen.findByRole('navigation', { name: 'صفحه‌بندی تراکنش‌های کیف پول' })
    ).toBeDefined();
    expect(
      screen.queryByRole('navigation', { name: 'صفحه‌بندی تراکنش‌های نوبت و بازپرداخت' })
    ).toBeNull();
  });

  it('returns to the appointment using the preserved appointment id', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/wallet') return wallet as never;
      if (url.startsWith('/wallet/transactions')) {
        return { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } as never;
      }
      return {} as never;
    });
    const onNavigate = vi.fn();

    render(<WalletPage returnAppointmentId={501} onNavigate={onNavigate} />);

    expect(await screen.findByText(/نوبت شماره ۵۰۱/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /بازگشت به نوبت/ }));
    expect(onNavigate).toHaveBeenCalledWith('appointment-detail', { id: 501 });
  });
});
