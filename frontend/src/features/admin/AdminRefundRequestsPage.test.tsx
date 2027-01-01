import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import AdminRefundRequestsPage from './AdminRefundRequestsPage';
import { refundService, type AdminRefundRequest } from '../../services/refundService';

vi.mock('../../services/refundService', () => ({
  refundService: {
    adminList: vi.fn(),
    adminGet: vi.fn(),
    adminApprove: vi.fn(),
    adminReject: vi.fn(),
    adminCompleteManual: vi.fn()
  }
}));

const mockedService = vi.mocked(refundService);

function makeRequest(overrides: Partial<AdminRefundRequest> = {}): AdminRefundRequest {
  return {
    id: 801,
    paymentId: 501,
    appointmentId: 601,
    requesterId: 10,
    requesterName: 'سارا محمدی',
    requesterEmail: 'sara@example.com',
    amount: '120000.00',
    currency: 'IRT',
    reason: 'عدم امکان حضور در نوبت',
    status: 'PENDING_REVIEW',
    statusMessage: 'درخواست استرداد ثبت شد و در انتظار بررسی پشتیبانی است.',
    paymentStatus: 'APPROVED',
    paymentPurpose: 'APPOINTMENT',
    fundingSource: 'GATEWAY',
    paymentAmount: '400000.00',
    capturedAmount: '400000.00',
    amountRefunded: '0.00',
    refundReservedAmount: '0.00',
    refundableAmount: '400000.00',
    paymentGateway: 'MOCK',
    paymentGatewayReference: 'REF-1',
    appointmentStatus: 'CONFIRMED',
    doctorId: 33,
    doctorName: 'دکتر مریم احمدی',
    createdAt: '2027-01-01T10:00:00Z',
    updatedAt: '2027-01-01T10:00:00Z',
    ...overrides
  };
}

function pageOf(content: AdminRefundRequest[]) {
  return {
    content,
    page: 0,
    size: 10,
    totalElements: content.length,
    totalPages: content.length ? 1 : 0
  } as never;
}

function detailOf(
  request: AdminRefundRequest,
  events: Array<Record<string, unknown>> = [
    {
      id: 1,
      fromStatus: null,
      toStatus: 'PENDING_REVIEW',
      actorId: 10,
      actorLabel: 'PATIENT:10',
      reason: request.reason,
      metadata: '{}',
      createdAt: '2027-01-01T10:00:00Z'
    }
  ]
) {
  return { request, events } as never;
}

describe('AdminRefundRequestsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockedService.adminList.mockResolvedValue(pageOf([makeRequest()]));
    mockedService.adminGet.mockResolvedValue(detailOf(makeRequest()));
  });

  afterEach(() => {
    cleanup();
  });

  it('lists requests and opens the review detail with original payment, appointment and audit history', async () => {
    render(<AdminRefundRequestsPage />);

    const card = await screen.findByTestId('admin-refund-request-801');
    expect(card.textContent).toContain('در انتظار بررسی');
    expect(card.textContent).toContain('سارا محمدی');
    expect(card.textContent).toContain('دکتر مریم احمدی');

    fireEvent.click(screen.getByRole('button', { name: 'مشاهده و بررسی' }));

    expect(await screen.findByText('جزئیات درخواست استرداد #۸۰۱')).toBeDefined();
    expect(mockedService.adminGet).toHaveBeenCalledWith(801);
    expect(screen.getByText(/شناسه پرداخت/)).toBeDefined();
    expect(screen.getByText('#۵۰۱')).toBeDefined();
    expect(screen.getByText(/بیمار #۱۰/)).toBeDefined();
    expect(screen.getByText('سابقه تغییر وضعیت')).toBeDefined();
    expect(screen.getByTestId('refund-event-1').textContent).toContain('در انتظار بررسی');
    expect(screen.getByRole('button', { name: 'تأیید درخواست' })).toBeDefined();
    expect(screen.getByRole('button', { name: 'رد درخواست' })).toBeDefined();
  });

  it('approves a pending request with a required reason and reloads the detail', async () => {
    mockedService.adminApprove.mockResolvedValue(
      makeRequest({ status: 'APPROVED', statusMessage: 'در صف پردازش', executionMode: 'SIMULATED' })
    );
    mockedService.adminGet
      .mockResolvedValueOnce(detailOf(makeRequest()))
      .mockResolvedValue(
        detailOf(
          makeRequest({
            status: 'APPROVED',
            decisionReason: 'تأیید شد',
            reviewerName: 'مدیر سامانه'
          }),
          [
            {
              id: 1,
              fromStatus: null,
              toStatus: 'PENDING_REVIEW',
              actorId: 10,
              actorLabel: 'PATIENT:10',
              reason: 'عدم امکان حضور در نوبت',
              createdAt: '2027-01-01T10:00:00Z'
            },
            {
              id: 2,
              fromStatus: 'PENDING_REVIEW',
              toStatus: 'APPROVED',
              actorId: 99,
              actorLabel: 'ADMIN:99',
              reason: 'تأیید شد',
              createdAt: '2027-01-01T11:00:00Z'
            }
          ]
        )
      );

    render(<AdminRefundRequestsPage />);
    fireEvent.click(await screen.findByRole('button', { name: 'مشاهده و بررسی' }));
    fireEvent.click(await screen.findByRole('button', { name: 'تأیید درخواست' }));

    expect(screen.getByText('تأیید درخواست استرداد')).toBeDefined();
    fireEvent.change(screen.getByLabelText(/دلیل تصمیم/), {
      target: { value: '  تأیید شد  ' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ثبت تأیید' }));

    await waitFor(() =>
      expect(mockedService.adminApprove).toHaveBeenCalledWith(801, 'تأیید شد')
    );
    expect(
      await screen.findByText(
        'درخواست استرداد تأیید شد. وضعیت پردازش بر اساس روش بازپرداخت به‌روزرسانی شد.'
      )
    ).toBeDefined();
    await waitFor(() => expect(mockedService.adminGet).toHaveBeenCalledTimes(2));
  });

  it('rejects a pending request with a reason', async () => {
    mockedService.adminReject.mockResolvedValue(
      makeRequest({ status: 'REJECTED', decisionReason: 'سند کافی نیست' })
    );

    render(<AdminRefundRequestsPage />);
    fireEvent.click(await screen.findByRole('button', { name: 'مشاهده و بررسی' }));
    fireEvent.click(await screen.findByRole('button', { name: 'رد درخواست' }));
    fireEvent.change(screen.getByLabelText(/دلیل تصمیم/), {
      target: { value: 'سند کافی نیست' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ثبت رد' }));

    await waitFor(() =>
      expect(mockedService.adminReject).toHaveBeenCalledWith(801, 'سند کافی نیست')
    );
    expect(
      await screen.findByText('درخواست استرداد رد شد و تصمیم در سابقه ثبت گردید.')
    ).toBeDefined();
  });

  it('requires an explicit reference to complete a manual-processing request', async () => {
    mockedService.adminGet.mockResolvedValue(
      detailOf(
        makeRequest({
          status: 'MANUAL_PROCESSING',
          executionMode: 'MANUAL',
          statusMessage: 'پردازش دستی لازم است'
        })
      )
    );
    mockedService.adminCompleteManual.mockResolvedValue(
      makeRequest({
        status: 'SUCCEEDED',
        executionMode: 'MANUAL',
        providerReference: 'BANK-123',
        completedAt: '2027-01-02T10:00:00Z'
      })
    );

    render(<AdminRefundRequestsPage />);
    fireEvent.click(await screen.findByRole('button', { name: 'مشاهده و بررسی' }));
    fireEvent.click(
      await screen.findByRole('button', { name: 'ثبت تکمیل بازپرداخت دستی' })
    );

    fireEvent.click(screen.getByRole('button', { name: 'ثبت تکمیل' }));
    expect(await screen.findByText('شناسه مرجع پرداخت دستی را وارد کنید.')).toBeDefined();
    expect(mockedService.adminCompleteManual).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText(/شناسه مرجع بازپرداخت دستی/), {
      target: { value: ' BANK-123 ' }
    });
    fireEvent.change(screen.getByLabelText('توضیح (اختیاری)'), {
      target: { value: 'واریز شد' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ثبت تکمیل' }));

    await waitFor(() =>
      expect(mockedService.adminCompleteManual).toHaveBeenCalledWith(801, 'BANK-123', 'واریز شد')
    );
    expect(
      await screen.findByText('تکمیل بازپرداخت دستی با مرجع ثبت‌شده تأیید شد.')
    ).toBeDefined();
  });

  it('shows an error state with retry when the list request fails', async () => {
    mockedService.adminList.mockRejectedValueOnce({ message: 'خطای دریافت درخواست‌ها' });

    render(<AdminRefundRequestsPage />);

    expect(await screen.findByText('خطای دریافت درخواست‌ها')).toBeDefined();
    mockedService.adminList.mockResolvedValue(pageOf([makeRequest()]));
    fireEvent.click(screen.getByRole('button', { name: /تلاش مجدد/ }));
    expect(await screen.findByTestId('admin-refund-request-801')).toBeDefined();
  });
});
