import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import PatientRefundRequestsSection from './PatientRefundRequestsSection';
import { refundService } from '../../services/refundService';

vi.mock('../../services/refundService', () => ({
  refundService: {
    listEligiblePayments: vi.fn(),
    listMyRequests: vi.fn(),
    create: vi.fn()
  }
}));

const mockedService = vi.mocked(refundService);

const eligiblePayment = {
  id: 501,
  amount: '400000.00',
  currency: 'IRT',
  status: 'APPROVED',
  purpose: 'APPOINTMENT',
  fundingSource: 'GATEWAY',
  appointmentId: 601
};

function pageOf(content: unknown[]) {
  return {
    content,
    page: 0,
    size: 20,
    totalElements: content.length,
    totalPages: content.length ? 1 : 0
  } as never;
}

describe('PatientRefundRequestsSection', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockedService.listEligiblePayments.mockResolvedValue([eligiblePayment] as never);
    mockedService.listMyRequests.mockResolvedValue(pageOf([]));
  });

  afterEach(() => {
    cleanup();
  });

  it('shows the patient requests with Persian status, reason and support feedback', async () => {
    mockedService.listMyRequests.mockResolvedValue(
      pageOf([
        {
          id: 801,
          paymentId: 501,
          appointmentId: 601,
          amount: '120000.00',
          currency: 'IRT',
          reason: 'عدم امکان حضور در نوبت',
          status: 'MANUAL_PROCESSING',
          statusMessage:
            'درخواست تأیید شد؛ درگاه بازپرداخت خودکار ندارد و بازپرداخت دستی توسط پشتیبانی در حال انجام است.',
          executionMode: 'MANUAL',
          decisionReason: 'تأیید شد',
          createdAt: '2027-01-01T10:00:00Z'
        }
      ])
    );

    render(<PatientRefundRequestsSection />);

    const row = await screen.findByTestId('patient-refund-request-801');
    expect(row.textContent).toContain('در حال پردازش دستی');
    expect(row.textContent).toContain('عدم امکان حضور در نوبت');
    expect(row.textContent).toContain('پردازش دستی پشتیبانی');
    expect(row.textContent).toContain('پاسخ پشتیبانی: تأیید شد');
    expect(row.textContent).toContain('درگاه بازپرداخت خودکار ندارد');
    expect(
      screen.getByText(/پرداخت نوبت تأییدشده‌ای برای ثبت درخواست استرداد جدید موجود نیست/)
    ).toBeDefined();
  });

  it('submits a refund request with an Idempotency-Key and refreshes the list', async () => {
    mockedService.create.mockResolvedValue({
      id: 802,
      paymentId: 501,
      appointmentId: 601,
      amount: '120000.00',
      currency: 'IRT',
      reason: 'انصراف از نوبت',
      status: 'PENDING_REVIEW'
    } as never);

    render(<PatientRefundRequestsSection />);
    await screen.findByRole('combobox', { name: 'پرداخت نوبت' });

    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'پرداخت نوبت' }));
    fireEvent.click(screen.getByRole('option', { name: /پرداخت #۵۰۱/ }));
    fireEvent.change(screen.getByLabelText('مبلغ درخواستی (تومان)'), {
      target: { value: '۱۲۰۰۰۰' }
    });
    fireEvent.change(screen.getByLabelText('دلیل درخواست استرداد'), {
      target: { value: '  انصراف از نوبت  ' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ثبت درخواست استرداد' }));

    expect(
      await screen.findByText('درخواست استرداد ثبت شد و در انتظار بررسی پشتیبانی است.')
    ).toBeDefined();
    expect(mockedService.create).toHaveBeenCalledWith(
      501,
      { amount: 120000, reason: 'انصراف از نوبت' },
      expect.stringMatching(/^refund-/)
    );
    await waitFor(() => expect(mockedService.listMyRequests).toHaveBeenCalledTimes(2));
  });

  it('reuses the same Idempotency-Key when retrying an unchanged failed submission', async () => {
    mockedService.create
      .mockRejectedValueOnce({ message: 'خطای موقت در ثبت درخواست' })
      .mockResolvedValueOnce({
        id: 803,
        paymentId: 501,
        appointmentId: 601,
        amount: '50000.00',
        currency: 'IRT',
        reason: 'دلیل تست',
        status: 'PENDING_REVIEW'
      } as never);

    render(<PatientRefundRequestsSection />);
    await screen.findByRole('combobox', { name: 'پرداخت نوبت' });
    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'پرداخت نوبت' }));
    fireEvent.click(screen.getByRole('option', { name: /پرداخت #۵۰۱/ }));
    fireEvent.change(screen.getByLabelText('مبلغ درخواستی (تومان)'), {
      target: { value: '50000' }
    });
    fireEvent.change(screen.getByLabelText('دلیل درخواست استرداد'), {
      target: { value: 'دلیل تست' }
    });

    fireEvent.click(screen.getByRole('button', { name: 'ثبت درخواست استرداد' }));
    expect(await screen.findByText('خطای موقت در ثبت درخواست')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'ثبت درخواست استرداد' }));

    await waitFor(() => expect(mockedService.create).toHaveBeenCalledTimes(2));
    const firstKey = mockedService.create.mock.calls[0][2];
    const secondKey = mockedService.create.mock.calls[1][2];
    expect(firstKey).toBeTruthy();
    expect(secondKey).toBe(firstKey);
    expect(
      await screen.findByText('درخواست استرداد ثبت شد و در انتظار بررسی پشتیبانی است.')
    ).toBeDefined();
  });

  it('validates the form locally and does not submit an invalid amount', async () => {
    render(<PatientRefundRequestsSection />);
    await screen.findByRole('combobox', { name: 'پرداخت نوبت' });

    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'پرداخت نوبت' }));
    fireEvent.click(screen.getByRole('option', { name: /پرداخت #۵۰۱/ }));
    fireEvent.change(screen.getByLabelText('مبلغ درخواستی (تومان)'), {
      target: { value: '-100' }
    });
    fireEvent.change(screen.getByLabelText('دلیل درخواست استرداد'), {
      target: { value: 'دلیل' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ثبت درخواست استرداد' }));

    expect(
      await screen.findByText('مبلغ باید عددی مثبت و حداکثر با دو رقم اعشار باشد.')
    ).toBeDefined();
    expect(mockedService.create).not.toHaveBeenCalled();
  });
});
