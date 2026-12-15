import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import TicketListPage from './TicketListPage';
import { apiRequest } from '../../services/apiClient';

vi.mock('../../services/apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

const meta = {
  categories: [
    {
      category: 'WALLET_TRANSACTION',
      label: 'تراکنش کیف پول',
      issueTypes: [{ issueType: 'FAILED_WITHDRAWAL', label: 'برداشت ناموفق' }]
    }
  ]
};

const ticket = {
  id: 71,
  category: 'WALLET_TRANSACTION',
  issueType: 'FAILED_WITHDRAWAL',
  subject: 'برداشت ناموفق',
  status: 'IN_REVIEW',
  createdAt: '2026-12-14T10:00:00Z',
  updatedAt: '2026-12-15T09:00:00Z',
  messageCount: 2
};

const pageOf = (content: unknown[]) => ({
  content,
  page: 0,
  size: 10,
  totalElements: content.length,
  totalPages: 1
});

function mockListBackend(options: { tickets?: unknown[]; meta?: unknown } = {}) {
  mockedApiRequest.mockImplementation(async (url: string) => {
    if (url === '/tickets/meta') return (options.meta ?? meta) as never;
    if (url.startsWith('/tickets?')) return pageOf(options.tickets ?? [ticket]) as never;
    return {} as never;
  });
}

describe('TicketListPage', () => {
  afterEach(cleanup);

  beforeEach(() => {
    mockedApiRequest.mockReset();
  });

  it('renders ticket summary fields and navigates to detail or create', async () => {
    mockListBackend();
    const onNavigate = vi.fn();
    render(<TicketListPage onNavigate={onNavigate} />);

    expect(await screen.findByText('برداشت ناموفق')).toBeDefined();
    expect(screen.getByText('شماره تیکت: #۷۱')).toBeDefined();
    expect(screen.getByText('در حال بررسی')).toBeDefined();
    expect(screen.getByText('دسته: کیف پول و تراکنش‌ها')).toBeDefined();
    await waitFor(() => {
      expect(screen.getByText('نوع مشکل: برداشت ناموفق')).toBeDefined();
    });

    fireEvent.click(screen.getByRole('button', { name: /مشاهده جزئیات تیکت/ }));
    expect(onNavigate).toHaveBeenCalledWith('ticket-detail', { id: 71 });

    fireEvent.click(screen.getByRole('button', { name: 'ثبت تیکت جدید' }));
    expect(onNavigate).toHaveBeenCalledWith('ticket-new');
  });

  it('reloads with the selected status filter and resets to the first page', async () => {
    mockListBackend();
    render(<TicketListPage onNavigate={vi.fn()} />);
    await screen.findByText('برداشت ناموفق');

    const statusSelect = screen.getByRole('combobox', { name: 'وضعیت' });
    fireEvent.mouseDown(statusSelect);
    fireEvent.click(await screen.findByRole('option', { name: 'حل‌شده' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith(
        '/tickets?page=0&size=10&status=RESOLVED'
      );
    });
  });

  it('shows the empty state with a create action when there are no tickets', async () => {
    mockListBackend({ tickets: [] });
    const onNavigate = vi.fn();
    render(<TicketListPage onNavigate={onNavigate} />);

    expect(await screen.findByText('هنوز تیکتی ثبت نکرده‌اید')).toBeDefined();
    const createButtons = screen.getAllByRole('button', { name: 'ثبت تیکت جدید' });
    fireEvent.click(createButtons[createButtons.length - 1]);
    expect(onNavigate).toHaveBeenCalledWith('ticket-new');
  });

  it('shows the error state and retries loading', async () => {
    let attempt = 0;
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/tickets/meta') return meta as never;
      attempt += 1;
      if (attempt === 1) {
        throw { status: 500, message: 'خطا در دریافت لیست تیکت‌ها.' };
      }
      return pageOf([ticket]) as never;
    });

    render(<TicketListPage onNavigate={vi.fn()} />);

    expect(await screen.findByText('خطا در دریافت لیست تیکت‌ها.')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /تلاش مجدد/ }));

    expect(await screen.findByText('برداشت ناموفق')).toBeDefined();
    expect(attempt).toBe(2);
  });
});
