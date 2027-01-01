import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import AdminTransactionsPage from './AdminTransactionsPage';
import { adminService, type AdminTransactionItem } from '../../services/adminService';

vi.mock('../../services/adminService', () => ({
  adminService: {
    listTransactions: vi.fn()
  }
}));

const mockedService = vi.mocked(adminService);

function setDesktop(desktop: boolean) {
  window.matchMedia = vi.fn().mockImplementation((query: string) => ({
    matches: desktop,
    media: query,
    onchange: null,
    addListener: vi.fn(),
    removeListener: vi.fn(),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    dispatchEvent: vi.fn()
  }));
}

const transaction: AdminTransactionItem = {
  id: 701,
  amount: '400000.00',
  currency: 'IRT',
  status: 'APPROVED',
  purpose: 'APPOINTMENT',
  fundingSource: 'GATEWAY',
  userId: 41,
  userName: 'سارا محمدی',
  doctorId: 12,
  doctorName: 'دکتر مریم احمدی',
  appointmentId: 501,
  appointmentStatus: 'CONFIRMED',
  gateway: 'MOCK',
  gatewayReference: 'REF-ALPHA-100',
  description: 'ویزیت قلب',
  createdAt: '2026-12-17T09:00:00Z',
  paidAt: '2026-12-17T09:01:00Z'
};

function pageOf(content: AdminTransactionItem[], totalPages = 1) {
  return {
    content,
    page: 0,
    size: 10,
    totalElements: content.length,
    totalPages
  };
}

describe('AdminTransactionsPage', () => {
  afterEach(() => {
    cleanup();
    vi.useRealTimers();
  });

  beforeEach(() => {
    vi.clearAllMocks();
    setDesktop(false);
    window.history.replaceState({}, '', '/admin/transactions');
    mockedService.listTransactions.mockResolvedValue(pageOf([transaction]));
  });

  it('renders mobile cards and sends initial filters, search and a Tehran day window', async () => {
    render(
      <AdminTransactionsPage
        initialParams={{
          purpose: 'APPOINTMENT',
          status: 'APPROVED',
          from: '2026-12-17',
          to: '2026-12-17',
          userId: '41',
          doctorId: '12',
          appointmentId: '501',
          q: 'alpha'
        }}
      />
    );

    expect(await screen.findByText('تراکنش #۷۰۱')).toBeDefined();
    expect(screen.getByText(/کاربر: سارا محمدی/)).toBeDefined();
    expect(screen.getByText(/پزشک: دکتر مریم احمدی/)).toBeDefined();
    expect(screen.getByText(/نوع تراکنش: پرداخت نوبت/)).toBeDefined();
    expect(screen.getByText(/نوبت: #۵۰۱/)).toBeDefined();
    expect(mockedService.listTransactions).toHaveBeenCalledWith(
      expect.objectContaining({
        purpose: 'APPOINTMENT',
        status: 'APPROVED',
        userId: 41,
        doctorId: 12,
        appointmentId: 501,
        q: 'alpha',
        from: '2026-12-16T20:30:00.000Z',
        to: '2026-12-17T20:30:00.000Z',
        page: 0,
        size: 10
      })
    );
    expect(window.location.search).toContain('purpose=APPOINTMENT');
    expect(window.location.search).toContain('q=alpha');
  });

  it('renders the desktop table for wide screens', async () => {
    setDesktop(true);
    render(<AdminTransactionsPage />);

    expect(await screen.findByRole('table', { name: 'جدول تراکنش‌ها' })).toBeDefined();
    expect(screen.getByText('#۷۰۱')).toBeDefined();
    expect(screen.getByText('REF-ALPHA-100')).toBeDefined();
    expect(screen.getByText('پرداخت نوبت')).toBeDefined();
    expect(screen.getByText('سارا محمدی')).toBeDefined();
    expect(screen.getByText('دکتر مریم احمدی')).toBeDefined();
    expect(screen.getByText('تأییدشده')).toBeDefined();
  });

  it('resets to the first page when filters change and debounces search', async () => {
    render(<AdminTransactionsPage initialParams={{ page: '2' }} />);
    await screen.findByText('تراکنش #۷۰۱');
    expect(mockedService.listTransactions).toHaveBeenLastCalledWith(
      expect.objectContaining({ page: 2 })
    );
    mockedService.listTransactions.mockClear();

    const purposeSelect = screen.getByRole('combobox', { name: 'نوع تراکنش' });
    fireEvent.mouseDown(purposeSelect);
    fireEvent.click(await screen.findByRole('option', { name: 'شارژ کیف پول' }));

    await waitFor(() => {
      expect(mockedService.listTransactions).toHaveBeenLastCalledWith(
        expect.objectContaining({ purpose: 'WALLET_TOP_UP', page: 0 })
      );
    });

    fireEvent.change(screen.getByLabelText('جست‌وجو در شناسه، نام کاربر، پزشک یا مرجع درگاه'), {
      target: { value: 'REF-BETA' }
    });

    await waitFor(
      () => {
        expect(mockedService.listTransactions).toHaveBeenLastCalledWith(
          expect.objectContaining({ q: 'REF-BETA', page: 0 })
        );
      },
      { timeout: 1500 }
    );
    await waitFor(() => {
      expect(window.location.search).toContain('q=REF-BETA');
    });
  });

  it('shows pagination and requests the next page', async () => {
    mockedService.listTransactions.mockResolvedValueOnce({
      content: [transaction],
      page: 0,
      size: 10,
      totalElements: 25,
      totalPages: 3
    });
    render(<AdminTransactionsPage />);
    await screen.findByText('تراکنش #۷۰۱');

    expect(
      screen.getByRole('navigation', { name: 'صفحه‌بندی تراکنش‌ها' })
    ).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => {
      expect(mockedService.listTransactions).toHaveBeenLastCalledWith(
        expect.objectContaining({ page: 1 })
      );
    });
  });

  it('shows the loading state while the list is pending', async () => {
    let resolvePage: (value: ReturnType<typeof pageOf>) => void = () => {};
    mockedService.listTransactions.mockReturnValueOnce(
      new Promise((resolve) => {
        resolvePage = resolve;
      })
    );
    render(<AdminTransactionsPage />);

    expect(screen.getByText('در حال دریافت تراکنش‌ها...')).toBeDefined();
    resolvePage(pageOf([transaction]));
    expect(await screen.findByText('تراکنش #۷۰۱')).toBeDefined();
  });

  it('shows the empty state with a clear filters action when filters are active', async () => {
    mockedService.listTransactions.mockResolvedValue(pageOf([]));
    render(<AdminTransactionsPage initialParams={{ status: 'APPROVED' }} />);

    expect(await screen.findByText('تراکنشی با این فیلترها یافت نشد')).toBeDefined();
    const clearButtons = screen.getAllByRole('button', { name: 'پاک‌کردن فیلترها' });
    fireEvent.click(clearButtons[clearButtons.length - 1]);

    await waitFor(() => {
      expect(mockedService.listTransactions).toHaveBeenLastCalledWith(
        expect.not.objectContaining({ status: 'APPROVED' })
      );
    });
  });

  it('shows the error state and retries loading', async () => {
    mockedService.listTransactions
      .mockRejectedValueOnce({ status: 500, message: 'خطا در دریافت لیست تراکنش‌ها.' })
      .mockResolvedValueOnce(pageOf([transaction]));

    render(<AdminTransactionsPage />);

    expect(await screen.findByText('خطا در دریافت لیست تراکنش‌ها.')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /تلاش مجدد/ }));
    expect(await screen.findByText('تراکنش #۷۰۱')).toBeDefined();
  });
});
