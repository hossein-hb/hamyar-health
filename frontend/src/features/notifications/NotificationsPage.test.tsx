import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import NotificationsPage from './NotificationsPage';
import { notificationService } from '../../services/notificationService';

vi.mock('../../services/notificationService', () => ({
  notificationService: {
    list: vi.fn(),
    markRead: vi.fn(),
    markAllRead: vi.fn()
  }
}));

const mockedService = vi.mocked(notificationService);

const ticketNotification = {
  id: 301,
  type: 'TICKET_UPDATED' as const,
  title: 'به‌روزرسانی وضعیت تیکت',
  body: 'وضعیت تیکت #71 به «حل‌شده» تغییر کرد.',
  entityType: 'TICKET' as const,
  entityId: 71,
  isRead: false,
  createdAt: '2026-12-15T09:00:00Z'
};

const expiryNotification = {
  id: 302,
  type: 'APPOINTMENT_PAYMENT_EXPIRED' as const,
  title: 'مهلت پرداخت نوبت تمام شد',
  body: 'مهلت پرداخت نوبت شما به پایان رسید و زمان آن دوباره آزاد شد.',
  entityType: 'APPOINTMENT' as const,
  entityId: 501,
  isRead: false,
  createdAt: '2026-12-16T09:00:00Z'
};

describe('NotificationsPage', () => {
  afterEach(cleanup);

  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('shows ticket notifications with the right label and opens the ticket on click', async () => {
    mockedService.list.mockResolvedValue({
      content: [ticketNotification],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1
    });
    mockedService.markRead.mockResolvedValue({ ...ticketNotification, isRead: true });
    const onNavigate = vi.fn();

    render(<NotificationsPage onNavigate={onNavigate} />);

    expect(await screen.findByText('به‌روزرسانی وضعیت تیکت')).toBeDefined();
    expect(screen.getByText('به‌روزرسانی تیکت')).toBeDefined();
    expect(screen.getByText('وضعیت تیکت #71 به «حل‌شده» تغییر کرد.')).toBeDefined();
    expect(screen.getByText('خوانده‌نشده')).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: /اعلان به‌روزرسانی وضعیت تیکت/ }));

    await waitFor(() => {
      expect(mockedService.markRead).toHaveBeenCalledWith(301);
      expect(onNavigate).toHaveBeenCalledWith('ticket-detail', { id: 71 });
    });
  });

  it('shows APPOINTMENT_PAYMENT_EXPIRED and opens the referenced appointment', async () => {
    mockedService.list.mockResolvedValue({
      content: [expiryNotification],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1
    });
    mockedService.markRead.mockResolvedValue({ ...expiryNotification, isRead: true });
    const onNavigate = vi.fn();

    render(<NotificationsPage onNavigate={onNavigate} />);

    expect(await screen.findByText('مهلت پرداخت نوبت تمام شد')).toBeDefined();
    expect(screen.getByText('پایان مهلت پرداخت')).toBeDefined();
    expect(
      screen.getByText('مهلت پرداخت نوبت شما به پایان رسید و زمان آن دوباره آزاد شد.')
    ).toBeDefined();
    expect(screen.getByText('برای مشاهده جزئیات نوبت کلیک کنید.')).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: /اعلان مهلت پرداخت نوبت تمام شد/ }));

    await waitFor(() => {
      expect(mockedService.markRead).toHaveBeenCalledWith(302);
      expect(onNavigate).toHaveBeenCalledWith('appointment-detail', { id: 501 });
    });
  });

  it('shows the empty state when there are no notifications', async () => {
    mockedService.list.mockResolvedValue({
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0
    });

    render(<NotificationsPage onNavigate={vi.fn()} />);

    expect(await screen.findByText('اعلانی وجود ندارد')).toBeDefined();
  });


  it('uses the shared Persian pager to move between notification pages', async () => {
    mockedService.list.mockResolvedValue({
      content: [ticketNotification],
      page: 0,
      size: 20,
      totalElements: 25,
      totalPages: 2
    });

    render(<NotificationsPage onNavigate={vi.fn()} />);
    expect(await screen.findByText('صفحه ۱ از ۲')).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: 'صفحه بعد' }));

    await waitFor(() => {
      expect(mockedService.list).toHaveBeenLastCalledWith({
        unreadOnly: false,
        page: 1,
        size: 20
      });
    });
  });

});
