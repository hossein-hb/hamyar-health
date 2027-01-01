import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import AdminFinancePage from './AdminFinancePage';
import { financialService } from '../../services/financialService';
import { addDaysToDateKey, todayDateKey } from '../../utils/jalali';
import { formatToman } from '../tickets/ticketLabels';

vi.mock('../../services/financialService', () => ({
  financialService: {
    getPlatformSummary: vi.fn(),
    listPlatformLedger: vi.fn()
  }
}));

const mockedService = vi.mocked(financialService);

const summary = {
  balance: '123456.78',
  currency: 'IRT',
  executionMode: 'SIMULATED',
  successfulIncomingPayments: '900000.00',
  totalRefunds: '125000.00',
  netPlatformRevenue: '36000.00'
};

const entries = [
  {
    id: 201,
    transactionType: 'APPOINTMENT_COMMISSION',
    amount: '40000.00',
    balanceAfter: '40000.00',
    referenceType: 'PAYMENT',
    referenceId: 51,
    appointmentId: 501,
    paymentId: 51,
    createdAt: '2027-01-10T10:00:00Z',
    executionMode: 'SIMULATED'
  },
  {
    id: 202,
    transactionType: 'COMMISSION_REVERSAL',
    amount: '10000.00',
    balanceAfter: '30000.00',
    referenceType: 'REFUND',
    referenceId: 71,
    appointmentId: 501,
    paymentId: 51,
    createdAt: '2027-01-11T10:00:00Z',
    executionMode: 'SIMULATED'
  }
];

function pageOf(content: typeof entries, totalPages = 1) {
  return {
    content,
    page: 0,
    size: 10,
    totalElements: content.length,
    totalPages
  };
}

describe('AdminFinancePage', () => {
  afterEach(() => {
    cleanup();
  });

  beforeEach(() => {
    vi.clearAllMocks();
    mockedService.getPlatformSummary.mockResolvedValue(summary);
    mockedService.listPlatformLedger.mockResolvedValue(pageOf(entries));
  });

  it('renders the four platform metrics and shows reversal rows as debits', async () => {
    render(<AdminFinancePage />);

    expect(await screen.findByRole('heading', { name: 'مالی پلتفرم' })).toBeDefined();
    await waitFor(() => {
      expect(screen.getByTestId('platform-current-balance').textContent).toContain(
        formatToman(summary.balance)
      );
    });
    expect(screen.getByTestId('platform-successful-payments').textContent).toContain(
      formatToman(summary.successfulIncomingPayments)
    );
    expect(screen.getByTestId('platform-total-refunds').textContent).toContain(
      formatToman(summary.totalRefunds)
    );
    expect(screen.getByTestId('platform-net-revenue').textContent).toContain(
      formatToman(summary.netPlatformRevenue)
    );
    expect(screen.getByText(/پرداخت‌های موفق نوبت در بازه، پیش از بازپرداخت/)).toBeDefined();
    expect(screen.getByText(/بازپرداخت‌های تکمیل‌شده در بازه/)).toBeDefined();
    expect(screen.getByText(/کارمزد و جریمه‌ها منهای برگشت‌ها در بازه/)).toBeDefined();
    expect(screen.getByText('برگشت کارمزد')).toBeDefined();
    expect(screen.getByText(formatToman(-10000))).toBeDefined();
    expect(mockedService.getPlatformSummary).toHaveBeenCalledWith({});
    expect(mockedService.listPlatformLedger).toHaveBeenCalledWith({ page: 0, size: 10 });
  });

  it('applies a 30-day Tehran date window to summary and ledger and resets the page', async () => {
    mockedService.listPlatformLedger.mockResolvedValue({
      content: entries,
      page: 0,
      size: 10,
      totalElements: 25,
      totalPages: 3
    });
    render(<AdminFinancePage />);
    await screen.findByRole('heading', { name: 'مالی پلتفرم' });
    await waitFor(() => expect(mockedService.listPlatformLedger).toHaveBeenCalled());

    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));
    await waitFor(() => {
      expect(mockedService.listPlatformLedger).toHaveBeenLastCalledWith(
        expect.objectContaining({ page: 1 })
      );
    });

    fireEvent.click(screen.getByRole('button', { name: '۳۰ روز اخیر' }));
    const today = todayDateKey();
    const fromDay = addDaysToDateKey(today, -29);
    const fromIso = new Date(`${fromDay}T00:00:00+03:30`).toISOString();
    const toIso = new Date(
      new Date(`${today}T00:00:00+03:30`).getTime() + 24 * 60 * 60 * 1000
    ).toISOString();

    await waitFor(() => {
      expect(mockedService.getPlatformSummary).toHaveBeenLastCalledWith({
        from: fromIso,
        to: toIso
      });
      expect(mockedService.listPlatformLedger).toHaveBeenLastCalledWith({
        from: fromIso,
        to: toIso,
        page: 0,
        size: 10
      });
    });
  });

  it('clears the date range with the all-times button', async () => {
    render(<AdminFinancePage />);
    await screen.findByRole('heading', { name: 'مالی پلتفرم' });
    await waitFor(() => expect(mockedService.getPlatformSummary).toHaveBeenCalled());

    fireEvent.click(screen.getByRole('button', { name: '۷ روز اخیر' }));
    await waitFor(() => {
      expect(mockedService.getPlatformSummary).toHaveBeenLastCalledWith(
        expect.objectContaining({ from: expect.any(String), to: expect.any(String) })
      );
    });

    fireEvent.click(screen.getByRole('button', { name: 'همه زمان‌ها' }));
    await waitFor(() => {
      expect(mockedService.getPlatformSummary).toHaveBeenLastCalledWith({});
      expect(mockedService.listPlatformLedger).toHaveBeenLastCalledWith({ page: 0, size: 10 });
    });
  });

  it('shows loading, empty ledger and error states with retry', async () => {
    let resolveSummary: (value: typeof summary) => void = () => {};
    let resolveLedger: (value: ReturnType<typeof pageOf>) => void = () => {};
    mockedService.getPlatformSummary.mockReturnValueOnce(
      new Promise((resolve) => {
        resolveSummary = resolve;
      })
    );
    mockedService.listPlatformLedger.mockReturnValueOnce(
      new Promise((resolve) => {
        resolveLedger = resolve;
      })
    );
    render(<AdminFinancePage />);

    expect(screen.getByText('در حال دریافت شاخص‌های مالی...')).toBeDefined();
    expect(screen.getByText('در حال بارگذاری اطلاعات...')).toBeDefined();
    resolveSummary(summary);
    resolveLedger(pageOf([]));

    expect(await screen.findByText('تراکنشی در دفتر پلتفرم ثبت نشده است')).toBeDefined();
    expect(await screen.findByTestId('platform-net-revenue')).toBeDefined();

    mockedService.getPlatformSummary.mockRejectedValueOnce({ message: 'خطای خلاصه مالی' });
    mockedService.listPlatformLedger.mockRejectedValueOnce({ message: 'خطای دفتر مالی' });
    cleanup();
    render(<AdminFinancePage />);

    expect(await screen.findByText('خطای خلاصه مالی')).toBeDefined();
    expect(await screen.findByText('خطای دفتر مالی')).toBeDefined();

    mockedService.getPlatformSummary.mockResolvedValue(summary);
    mockedService.listPlatformLedger.mockResolvedValue(pageOf(entries));
    const retryButtons = screen.getAllByRole('button', { name: /تلاش مجدد/ });
    fireEvent.click(retryButtons[0]);
    expect(await screen.findByTestId('platform-current-balance')).toBeDefined();
  });
});
