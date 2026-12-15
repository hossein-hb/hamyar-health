import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import TicketDetailPage from './TicketDetailPage';
import { apiRequest } from '../../services/apiClient';

vi.mock('../../services/apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

const meta = {
  categories: [
    {
      category: 'OTHER',
      label: 'سایر',
      issueTypes: [{ issueType: 'OTHER', label: 'سایر' }]
    }
  ]
};

const baseTicket = {
  id: 71,
  category: 'OTHER',
  issueType: 'OTHER',
  subject: 'مشکل ثبت نوبت',
  description: 'مبلغ از حساب کم شد ولی نوبت ثبت نشد.',
  status: 'OPEN',
  createdAt: '2026-12-14T10:00:00Z',
  updatedAt: '2026-12-15T09:00:00Z',
  resolvedAt: null,
  messageCount: 0,
  messages: []
};

describe('TicketDetailPage', () => {
  afterEach(cleanup);

  beforeEach(() => {
    mockedApiRequest.mockReset();
    window.history.replaceState({}, '', '/tickets/71');
  });

  it('shows the waiting message when the ticket has no replies yet', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/tickets/meta') return meta as never;
      return baseTicket as never;
    });
    render(<TicketDetailPage ticketId={71} onNavigate={vi.fn()} />);

    expect(await screen.findByText('درخواست شما ثبت شده و در انتظار رسیدگی است.')).toBeDefined();
    expect(screen.queryByLabelText(/پاسخ/)).toBeNull();
  });

  it('shows support messages and the resolved result date', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/tickets/meta') return meta as never;
      return {
        ...baseTicket,
        status: 'RESOLVED',
        updatedAt: '2026-12-16T10:00:00Z',
        resolvedAt: '2026-12-16T10:00:00Z',
        messageCount: 2,
        messages: [
          {
            id: 81,
            message: 'در حال بررسی هستیم.',
            createdAt: '2026-12-15T09:00:00Z',
            senderType: 'SUPPORT',
            senderLabel: 'پشتیبان همیار'
          },
          {
            id: 82,
            message: 'مشکل برطرف شد.',
            createdAt: '2026-12-16T10:00:00Z',
            senderType: 'SUPPORT',
            senderLabel: 'پشتیبان همیار'
          }
        ]
      } as never;
    });
    render(<TicketDetailPage ticketId={71} onNavigate={vi.fn()} />);

    expect(await screen.findByText('این تیکت حل شده است.')).toBeDefined();
    expect(screen.getByText(/تاریخ ثبت نتیجه:/)).toBeDefined();
    expect(screen.getAllByText('پشتیبان همیار')).toHaveLength(2);
    expect(screen.getByText('در حال بررسی هستیم.')).toBeDefined();
    expect(screen.getByText('مشکل برطرف شد.')).toBeDefined();
  });

  it('shows the error state and returns to the ticket list', async () => {
    mockedApiRequest.mockImplementation(async () => {
      throw { status: 404, message: 'تیکت یافت نشد' };
    });
    const onNavigate = vi.fn();
    render(<TicketDetailPage ticketId={999} onNavigate={onNavigate} />);

    await waitFor(() => expect(screen.getByText('تیکت یافت نشد')).toBeDefined());
    fireEvent.click(screen.getByRole('button', { name: 'بازگشت به تیکت‌های من' }));
    expect(onNavigate).toHaveBeenCalledWith('tickets-list');
  });
});
