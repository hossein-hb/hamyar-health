import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import AdminTicketListPage from './AdminTicketListPage';
import { adminTicketService, type AdminTicketSummary } from '../../services/adminTicketService';

vi.mock('../../services/adminTicketService', () => ({
  adminTicketService: {
    list: vi.fn(),
    stats: vi.fn()
  },
  isTicketConflict: vi.fn()
}));

const mockedService = vi.mocked(adminTicketService);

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

const stats = {
  total: 20,
  open: 5,
  inReview: 3,
  resolved: 10,
  rejected: 2,
  unassigned: 4
};

const ticket: AdminTicketSummary = {
  id: 71,
  category: 'WALLET_TRANSACTION',
  issueType: 'FAILED_WITHDRAWAL',
  subject: 'برداشت ناموفق',
  status: 'OPEN',
  priority: 'HIGH',
  createdAt: '2026-12-14T10:00:00Z',
  updatedAt: '2026-12-15T09:00:00Z',
  messageCount: 2,
  requester: { id: 1, displayName: 'سارا محمدی', role: 'PATIENT' },
  assignedTo: null
};

function pageOf(content: AdminTicketSummary[]) {
  return {
    content,
    page: 0,
    size: 10,
    totalElements: content.length,
    totalPages: 1
  };
}

describe('AdminTicketListPage', () => {
  afterEach(() => {
    cleanup();
    vi.useRealTimers();
  });

  beforeEach(() => {
    vi.clearAllMocks();
    setDesktop(false);
    window.history.replaceState({}, '', '/admin/tickets');
    mockedService.stats.mockResolvedValue(stats);
    mockedService.list.mockResolvedValue(pageOf([ticket]));
  });

  it('renders statistics, mobile cards and opens the detail with the current filters', async () => {
    mockedService.list.mockResolvedValue(pageOf([ticket]));
    const onNavigate = vi.fn();
    render(<AdminTicketListPage initialParams={{ status: 'OPEN' }} onNavigate={onNavigate} />);

    expect(await screen.findByText('برداشت ناموفق')).toBeDefined();
    expect(screen.getByText('کل تیکت‌ها')).toBeDefined();
    expect(screen.getByText('۲۰')).toBeDefined();
    expect(screen.getAllByText('بدون مسئول').length).toBeGreaterThan(0);
    const byParagraph = (text: string) =>
      screen.getByText(
        (_, element) => element?.tagName.toLowerCase() === 'p' && element.textContent === text
      );
    expect(byParagraph('ثبت‌کننده: سارا محمدی (بیمار)')).toBeDefined();
    expect(byParagraph('دسته: کیف پول و تراکنش‌ها')).toBeDefined();
    expect(byParagraph('نوع مشکل: برداشت ناموفق')).toBeDefined();
    expect(byParagraph('اولویت: زیاد')).toBeDefined();
    expect(mockedService.list).toHaveBeenCalledWith(
      expect.objectContaining({ status: 'OPEN', page: 0, size: 10 })
    );

    fireEvent.click(screen.getByRole('button', { name: /مشاهده تیکت برداشت ناموفق/ }));
    expect(onNavigate).toHaveBeenCalledWith('admin-ticket-detail', {
      id: 71,
      returnQuery: 'status=OPEN'
    });
  });

  it('renders the desktop table for wide screens', async () => {
    setDesktop(true);
    render(<AdminTicketListPage onNavigate={vi.fn()} />);

    expect(await screen.findByRole('table')).toBeDefined();
    expect(screen.getByText('تخصیص نیافته')).toBeDefined();
    expect(screen.getByText('#۷۱')).toBeDefined();
  });

  it('debounces search and synchronizes filters to the URL query string', async () => {
    render(<AdminTicketListPage onNavigate={vi.fn()} />);
    await screen.findByText('برداشت ناموفق');
    mockedService.list.mockClear();

    fireEvent.change(screen.getByLabelText('جست‌وجو در عنوان یا شماره تیکت'), {
      target: { value: 'برداشت' }
    });

    await waitFor(
      () => {
        expect(mockedService.list).toHaveBeenCalledWith(
          expect.objectContaining({ q: 'برداشت', page: 0 })
        );
      },
      { timeout: 1500 }
    );
    await waitFor(() => {
      expect(window.location.search).toContain('q=%D8%A8%D8%B1%D8%AF%D8%A7%D8%B4%D8%AA');
    });
  });

  it('resets the issue type when the category no longer allows it and keeps assigned filters exclusive', async () => {
    render(
      <AdminTicketListPage
        initialParams={{ category: 'WALLET_TRANSACTION', issueType: 'FAILED_WITHDRAWAL' }}
        onNavigate={vi.fn()}
      />
    );
    await screen.findByText('برداشت ناموفق');

    const categorySelect = screen.getByRole('combobox', { name: 'دسته' });
    fireEvent.mouseDown(categorySelect);
    fireEvent.click(await screen.findByRole('option', { name: 'سایر مشکلات' }));

    await waitFor(() => {
      const calls = mockedService.list.mock.calls;
      const lastCall = calls[calls.length - 1]?.[0];
      expect(lastCall?.category).toBe('OTHER');
      expect(lastCall?.issueType).toBeUndefined();
    });

    fireEvent.click(screen.getByLabelText('فقط تیکت‌های من'));
    await waitFor(() => {
      expect(mockedService.list).toHaveBeenLastCalledWith(
        expect.objectContaining({ assignedToMe: true })
      );
    });
    fireEvent.click(screen.getByLabelText('بدون مسئول'));

    await waitFor(() => {
      expect(mockedService.list).toHaveBeenLastCalledWith(
        expect.objectContaining({ unassigned: true })
      );
    });
    const calls = mockedService.list.mock.calls;
    const lastCall = calls[calls.length - 1]?.[0];
    expect(lastCall?.assignedToMe).toBeUndefined();
  });

  it('handles pagination, empty state and error retry', async () => {
    mockedService.list.mockResolvedValueOnce({
      content: [ticket],
      page: 0,
      size: 10,
      totalElements: 25,
      totalPages: 3
    });
    render(<AdminTicketListPage onNavigate={vi.fn()} />);
    await screen.findByText('برداشت ناموفق');

    fireEvent.click(screen.getByRole('button', { name: /page 2|صفحه ۲/ }));
    await waitFor(() => {
      expect(mockedService.list).toHaveBeenLastCalledWith(
        expect.objectContaining({ page: 1 })
      );
    });
  });

  it('shows the error state and retries loading', async () => {
    mockedService.list
      .mockRejectedValueOnce({ status: 500, message: 'خطا در دریافت لیست تیکت‌ها.' })
      .mockResolvedValueOnce(pageOf([ticket]));

    render(<AdminTicketListPage onNavigate={vi.fn()} />);

    expect(await screen.findByText('خطا در دریافت لیست تیکت‌ها.')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /تلاش مجدد/ }));
    expect(await screen.findByText('برداشت ناموفق')).toBeDefined();
  });

  it('shows the empty state with a clear filters action when filters are active', async () => {
    mockedService.list.mockResolvedValue(pageOf([]));
    render(<AdminTicketListPage initialParams={{ status: 'RESOLVED' }} onNavigate={vi.fn()} />);

    expect(await screen.findByText('تیکتی با این فیلترها یافت نشد')).toBeDefined();
    const clearButtons = screen.getAllByRole('button', { name: 'حذف فیلترها' });
    fireEvent.click(clearButtons[clearButtons.length - 1]);
    await waitFor(() => {
      expect(mockedService.list).toHaveBeenLastCalledWith(
        expect.not.objectContaining({ status: 'RESOLVED' })
      );
    });
  });
});
