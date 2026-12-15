import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup, within } from '@testing-library/react';
import AdminTicketDetailPage from './AdminTicketDetailPage';
import {
  adminTicketService,
  type AdminTicketDetail,
  type AdminTicketMessage
} from '../../services/adminTicketService';

vi.mock('../../services/adminTicketService', async () => {
  const actual = await vi.importActual<typeof import('../../services/adminTicketService')>(
    '../../services/adminTicketService'
  );
  return {
    ...actual,
    adminTicketService: {
      list: vi.fn(),
      stats: vi.fn(),
      detail: vi.fn(),
      updateStatus: vi.fn(),
      updatePriority: vi.fn(),
      reply: vi.fn()
    }
  };
});

const mockedService = vi.mocked(adminTicketService);

const baseDetail: AdminTicketDetail = {
  id: 71,
  category: 'OTHER',
  issueType: 'OTHER',
  subject: 'مشکل ثبت نوبت',
  description: 'مبلغ از حساب کم شد ولی نوبت ثبت نشد.',
  status: 'OPEN',
  priority: null,
  createdAt: '2026-12-14T10:00:00Z',
  updatedAt: '2026-12-15T09:00:00Z',
  messageCount: 1,
  requester: { id: 1, displayName: 'سارا محمدی', role: 'PATIENT' },
  requesterEmail: 'sara@example.com',
  requesterPhone: '09121234567',
  assignedTo: null,
  walletTransaction: null,
  doctorFinancialTransaction: null,
  appointment: null,
  resolvedAt: null,
  messages: [
    {
      id: 81,
      message: 'پیام اولیه کاربر',
      createdAt: '2026-12-14T10:05:00Z',
      senderType: 'USER',
      senderId: 1,
      senderName: 'سارا محمدی',
      senderRole: 'PATIENT'
    }
  ]
};

const resolvedDetail: AdminTicketDetail = {
  ...baseDetail,
  status: 'RESOLVED',
  resolvedAt: '2026-12-16T10:00:00Z',
  assignedTo: { id: 4, displayName: 'علی رضایی' }
};

const adminReply: AdminTicketMessage = {
  id: 82,
  message: 'موضوع بررسی شد',
  createdAt: '2026-12-15T09:30:00Z',
  senderType: 'SUPPORT',
  senderId: 4,
  senderName: 'علی رضایی',
  senderRole: 'ADMIN'
};

describe('AdminTicketDetailPage', () => {
  afterEach(cleanup);

  beforeEach(() => {
    vi.clearAllMocks();
    window.history.replaceState({}, '', '/admin/tickets/71');
  });

  it('shows requester, description, conversation and navigates back with the saved filters', async () => {
    mockedService.detail.mockResolvedValue(baseDetail);
    const onNavigate = vi.fn();
    render(
      <AdminTicketDetailPage
        ticketId={71}
        initialParams={{ returnQuery: 'status=OPEN&priority=HIGH&page=1' }}
        onNavigate={onNavigate}
      />
    );

    expect(await screen.findByText('مشکل ثبت نوبت')).toBeDefined();
    expect(screen.getByText('سارا محمدی')).toBeDefined();
    expect(screen.getByText('سارا محمدی — بیمار')).toBeDefined();
    expect(screen.getByText('sara@example.com')).toBeDefined();
    expect(screen.getByText('09121234567')).toBeDefined();
    expect(screen.getByText('تخصیص نیافته')).toBeDefined();
    expect(screen.getByText('مبلغ از حساب کم شد ولی نوبت ثبت نشد.')).toBeDefined();
    expect(screen.getByText('پیام اولیه کاربر')).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: 'بازگشت به لیست تیکت‌ها' }));
    expect(onNavigate).toHaveBeenCalledWith('admin-tickets', {
      status: 'OPEN',
      priority: 'HIGH',
      page: '1'
    });
  });

  it('requires a note for REJECTED, sends it and shows the closed result', async () => {
    mockedService.detail.mockResolvedValue(baseDetail);
    mockedService.updateStatus.mockResolvedValue({
      ...baseDetail,
      status: 'REJECTED',
      resolvedAt: '2026-12-15T10:00:00Z'
    });
    render(<AdminTicketDetailPage ticketId={71} onNavigate={vi.fn()} />);
    await screen.findByText('مشکل ثبت نوبت');

    fireEvent.click(screen.getByRole('button', { name: 'رد تیکت' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'ثبت رد تیکت' }));

    expect(await screen.findByText('ثبت توضیح برای این وضعیت الزامی است.')).toBeDefined();
    expect(mockedService.updateStatus).not.toHaveBeenCalled();

    fireEvent.change(within(dialog).getByLabelText(/توضیح نتیجه/), {
      target: { value: 'خارج از موضوع است' }
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'ثبت رد تیکت' }));

    await waitFor(() => {
      expect(mockedService.updateStatus).toHaveBeenCalledWith(71, {
        status: 'REJECTED',
        note: 'خارج از موضوع است'
      });
    });
    expect(await screen.findByText('این تیکت رد شده است.')).toBeDefined();
    expect(screen.getAllByText(/تاریخ ثبت نتیجه:/).length).toBeGreaterThan(0);
    expect(screen.queryByRole('button', { name: 'شروع بررسی' })).toBeNull();
  });

  it('shows the server transition to IN_REVIEW and the assignment after replying to an OPEN ticket', async () => {
    const inReview: AdminTicketDetail = {
      ...baseDetail,
      status: 'IN_REVIEW',
      assignedTo: { id: 4, displayName: 'علی رضایی' },
      messageCount: 2,
      messages: [...baseDetail.messages, adminReply]
    };
    mockedService.detail.mockResolvedValueOnce(baseDetail).mockResolvedValueOnce(inReview);
    mockedService.reply.mockResolvedValue(adminReply);
    render(<AdminTicketDetailPage ticketId={71} onNavigate={vi.fn()} />);
    await screen.findByText('مشکل ثبت نوبت');

    fireEvent.change(screen.getByLabelText('پاسخ به کاربر'), {
      target: { value: '  موضوع بررسی شد  ' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ارسال پاسخ' }));

    await waitFor(() => {
      expect(mockedService.reply).toHaveBeenCalledWith(71, 'موضوع بررسی شد');
    });
    expect(await screen.findByText('پاسخ شما ثبت شد.')).toBeDefined();
    expect(await screen.findByText('موضوع بررسی شد')).toBeDefined();
    expect(screen.getByText('علی رضایی — ادمین')).toBeDefined();
    expect(screen.getByText('در حال بررسی')).toBeDefined();
    expect(screen.getByText('علی رضایی')).toBeDefined();
    expect(mockedService.detail).toHaveBeenCalledTimes(2);
  });

  it('shows a 422 reply field error near the reply input', async () => {
    mockedService.detail.mockResolvedValue(baseDetail);
    mockedService.reply.mockRejectedValue({
      status: 422,
      code: 'VAL-010',
      message: 'اطلاعات ارسالی معتبر نیست',
      fieldErrors: [{ field: 'message', message: 'متن پاسخ معتبر نیست.' }]
    });
    render(<AdminTicketDetailPage ticketId={71} onNavigate={vi.fn()} />);
    await screen.findByText('مشکل ثبت نوبت');

    fireEvent.change(screen.getByLabelText('پاسخ به کاربر'), {
      target: { value: 'پاسخ' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ارسال پاسخ' }));

    expect(await screen.findByText('متن پاسخ معتبر نیست.')).toBeDefined();
    expect(screen.getByRole('alert').textContent).toContain('اطلاعات ارسالی معتبر نیست');
  });

  it('reloads the ticket after a 409 conflict and explains that another admin changed it', async () => {
    mockedService.detail.mockResolvedValueOnce(baseDetail).mockResolvedValueOnce(resolvedDetail);
    mockedService.updateStatus.mockRejectedValue({
      status: 409,
      code: 'BIZ-004',
      message: 'تغییر وضعیت از IN_REVIEW به IN_REVIEW مجاز نیست'
    });
    render(<AdminTicketDetailPage ticketId={71} onNavigate={vi.fn()} />);
    await screen.findByText('مشکل ثبت نوبت');

    fireEvent.click(screen.getByRole('button', { name: 'شروع بررسی' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'شروع بررسی' }));

    expect(await screen.findByText(/تغییر کرده است/)).toBeDefined();
    expect(mockedService.detail).toHaveBeenCalledTimes(2);
    expect(await screen.findByText('این تیکت حل شده است.')).toBeDefined();
  });

  it('changes priority without a success notification and supports clearing it', async () => {
    mockedService.detail.mockResolvedValue({ ...baseDetail, priority: 'LOW' });
    mockedService.updatePriority.mockResolvedValue({ ...baseDetail, priority: 'HIGH' });
    render(<AdminTicketDetailPage ticketId={71} onNavigate={vi.fn()} />);
    await screen.findByText('مشکل ثبت نوبت');

    const prioritySelect = screen.getByRole('combobox', { name: 'اولویت' });
    fireEvent.mouseDown(prioritySelect);
    fireEvent.click(await screen.findByRole('option', { name: 'زیاد' }));

    await waitFor(() => {
      expect(mockedService.updatePriority).toHaveBeenCalledWith(71, 'HIGH');
    });
    expect(screen.queryByText(/تغییر کرد/)).toBeNull();
    expect(screen.queryByText(/ثبت شد/)).toBeNull();
  });

  it('shows a closed-ticket result summary and the financial refund warning without action controls', async () => {
    mockedService.detail.mockResolvedValue({
      ...resolvedDetail,
      category: 'WALLET_TRANSACTION',
      issueType: 'FAILED_WITHDRAWAL',
      walletTransaction: {
        id: 41,
        type: 'DEBIT',
        amount: '50000.00',
        balanceAfter: '10000.00',
        referenceType: 'APPOINTMENT_PAYMENT',
        referenceId: 501,
        description: 'پرداخت نوبت',
        createdAt: '2026-12-14T09:00:00Z'
      }
    });
    render(<AdminTicketDetailPage ticketId={71} onNavigate={vi.fn()} />);

    expect(await screen.findByText('این تیکت حل شده است.')).toBeDefined();
    expect(screen.getAllByText(/تاریخ ثبت نتیجه:/).length).toBeGreaterThan(0);
    expect(screen.getByText('هشدار مالی')).toBeDefined();
    expect(screen.getByText(/هیچ وجهی را/)).toBeDefined();
    expect(screen.getByText('تراکنش کیف پول مرتبط')).toBeDefined();
    expect(screen.getByText('پرداخت نوبت')).toBeDefined();
    expect(screen.queryByRole('button', { name: 'حل تیکت' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'رد تیکت' })).toBeNull();
    expect(screen.queryByLabelText('پاسخ به کاربر')).toBeNull();
    expect(screen.getByText('این تیکت بسته شده است و پاسخ جدید مجاز نیست.')).toBeDefined();
  });
});
