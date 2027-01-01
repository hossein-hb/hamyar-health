import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import DoctorWalletPage from './DoctorWalletPage';
import { apiRequest } from '../../services/apiClient';
import { formatToman } from '../tickets/ticketLabels';

vi.mock('../../services/apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

const wallet = {
  id: 18,
  doctorId: 42,
  balance: '450000.00',
  outstandingDebt: '25000.00',
  currency: 'IRT',
  executionMode: 'SIMULATED',
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-16T10:00:00Z'
};

const transaction = {
  id: 201,
  transactionType: 'APPOINTMENT_EARNING',
  direction: 'CREDIT',
  amount: '450000.00',
  balanceAfter: '450000.00',
  outstandingDebtAfter: '25000.00',
  currency: 'IRT',
  status: 'COMPLETED',
  referenceType: 'PAYMENT',
  referenceId: 51,
  appointmentId: 501,
  paymentId: 51,
  withdrawalId: null,
  createdAt: '2026-12-15T10:00:00Z',
  executionMode: 'SIMULATED'
};

const emptyPage = {
  content: [],
  page: 0,
  size: 20,
  totalElements: 0,
  totalPages: 0
};

describe('DoctorWalletPage', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
  });

  afterEach(cleanup);

  it('shows the doctor wallet balance, debt, and transaction history from the backend', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/wallet/doctor') return wallet as never;
      if (url === '/wallet/doctor/transactions?page=0&size=20') {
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

    render(<DoctorWalletPage />);

    expect(await screen.findByTestId('doctor-wallet-balance')).toBeDefined();
    expect(screen.getByTestId('doctor-wallet-balance').textContent).toBe(formatToman(450000));
    expect(screen.getByTestId('doctor-wallet-debt').textContent).toBe(formatToman(25000));
    const entry = screen.getByTestId('doctor-wallet-transaction-201');
    expect(entry.textContent).toContain('درآمد جلسه');
    expect(entry.textContent).toContain(formatToman(450000));
    expect(entry.textContent).toContain('تکمیل‌شده');
    expect(entry.textContent).toContain('افزایش موجودی');
    expect(entry.textContent).toContain('موجودی پس از تراکنش');
    expect(entry.textContent).toContain('مرجع: پرداخت #51');
    expect(mockedApiRequest).toHaveBeenCalledWith('/wallet/doctor');
    expect(mockedApiRequest).toHaveBeenCalledWith('/wallet/doctor/transactions?page=0&size=20');
  });

  it('shows an empty state when the doctor has no transactions', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/wallet/doctor') return wallet as never;
      if (url.startsWith('/wallet/doctor/transactions')) return emptyPage as never;
      return {} as never;
    });

    render(<DoctorWalletPage />);

    expect(await screen.findByText('تراکنشی در کیف پول شما ثبت نشده است')).toBeDefined();
    expect(screen.queryByRole('button', { name: /شارژ|برداشت/ })).toBeNull();
  });

  it('requests the next page of transactions independently', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/wallet/doctor') return wallet as never;
      if (url === '/wallet/doctor/transactions?page=0&size=20') {
        return {
          content: [transaction],
          page: 0,
          size: 20,
          totalElements: 25,
          totalPages: 2
        } as never;
      }
      if (url === '/wallet/doctor/transactions?page=1&size=20') {
        return {
          content: [{ ...transaction, id: 202, transactionType: 'WITHDRAWAL', direction: 'DEBIT' }],
          page: 1,
          size: 20,
          totalElements: 25,
          totalPages: 2
        } as never;
      }
      return {} as never;
    });

    render(<DoctorWalletPage />);

    const pager = await screen.findByRole('navigation', {
      name: 'صفحه‌بندی تراکنش‌های کیف پول پزشک'
    });
    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith(
        '/wallet/doctor/transactions?page=1&size=20'
      );
    });
    expect(await screen.findByTestId('doctor-wallet-transaction-202')).toBeDefined();
    expect(screen.getByTestId('doctor-wallet-transaction-202').textContent).toContain('برداشت');
    expect(pager).toBeDefined();
  });

  it('shows a load error and retries successfully', async () => {
    let attempts = 0;
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/wallet/doctor') {
        attempts += 1;
        if (attempts === 1) {
          return Promise.reject({ status: 500, message: 'خطای سرور' });
        }
        return wallet as never;
      }
      if (url.startsWith('/wallet/doctor/transactions')) return emptyPage as never;
      return {} as never;
    });

    render(<DoctorWalletPage />);

    expect(await screen.findByText('خطای سرور')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /تلاش مجدد/ }));

    expect(await screen.findByTestId('doctor-wallet-balance')).toBeDefined();
    expect(attempts).toBe(2);
  });

  it('exposes no balance or transaction mutation controls to the doctor', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/wallet/doctor') return wallet as never;
      if (url.startsWith('/wallet/doctor/transactions')) return emptyPage as never;
      return {} as never;
    });

    render(<DoctorWalletPage />);
    await screen.findByTestId('doctor-wallet-balance');

    expect(screen.queryByRole('button', { name: /شارژ|برداشت|واریز/ })).toBeNull();
    const writeCalls = mockedApiRequest.mock.calls.filter(
      ([, options]) => options && (options as { method?: string }).method
    );
    expect(writeCalls).toHaveLength(0);
  });
});
