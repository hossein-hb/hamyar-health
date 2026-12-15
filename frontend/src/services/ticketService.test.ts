import { describe, it, expect, vi, beforeEach } from 'vitest';
import { apiRequest } from './apiClient';
import { ticketService, toTicketError } from './ticketService';

vi.mock('./apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

describe('ticketService', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
  });

  it('loads ticket meta from /tickets/meta', async () => {
    const meta = { categories: [] };
    mockedApiRequest.mockResolvedValue(meta as never);

    const result = await ticketService.getMeta();

    expect(mockedApiRequest).toHaveBeenCalledWith('/tickets/meta');
    expect(result).toEqual(meta);
  });

  it('creates a ticket with POST /tickets and the given payload', async () => {
    const payload = {
      category: 'WALLET_TRANSACTION' as const,
      issueType: 'FAILED_WITHDRAWAL' as const,
      subject: 'برداشت ناموفق',
      description: 'مبلغ از حساب کم شد ولی برداشت انجام نشد.',
      walletTransactionId: 41
    };
    mockedApiRequest.mockResolvedValue({ id: 900 } as never);

    const result = await ticketService.create(payload);

    expect(mockedApiRequest).toHaveBeenCalledWith('/tickets', {
      method: 'POST',
      body: payload
    });
    expect(result.id).toBe(900);
  });

  it('lists tickets with page, size, status and category filters', async () => {
    mockedApiRequest.mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0
    } as never);

    await ticketService.list({
      page: 1,
      size: 10,
      status: 'IN_REVIEW',
      category: 'APPOINTMENT_SESSION'
    });

    expect(mockedApiRequest).toHaveBeenCalledWith(
      '/tickets?page=1&size=10&status=IN_REVIEW&category=APPOINTMENT_SESSION'
    );
  });

  it('omits empty filters from the list query', async () => {
    mockedApiRequest.mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0
    } as never);

    await ticketService.list({ page: 0, size: 10 });

    expect(mockedApiRequest).toHaveBeenCalledWith('/tickets?page=0&size=10');
  });

  it('loads one ticket detail by id', async () => {
    mockedApiRequest.mockResolvedValue({ id: 71 } as never);

    await ticketService.detail(71);

    expect(mockedApiRequest).toHaveBeenCalledWith('/tickets/71');
  });

  it('normalizes duplicate active ticket conflicts with a clear Persian message', () => {
    const info = toTicketError({
      status: 409,
      code: 'BIZ-004',
      message: 'برای این تراکنش یک تیکت باز دارید'
    });

    expect(info.status).toBe(409);
    expect(info.code).toBe('BIZ-004');
    expect(info.message).toContain('تیکت باز وجود دارد');
  });

  it('extracts field errors from a 422 validation error', () => {
    const info = toTicketError(
      {
        status: 422,
        code: 'VAL-010',
        message: 'اطلاعات ارسالی معتبر نیست',
        fieldErrors: [
          { field: 'subject', message: 'عنوان تیکت الزامی است' },
          { field: 'appointmentId', message: 'شناسه نوبت الزامی است' }
        ]
      },
      'خطا در ثبت تیکت.'
    );

    expect(info.message).toBe('اطلاعات ارسالی معتبر نیست');
    expect(info.fieldErrors).toEqual({
      subject: 'عنوان تیکت الزامی است',
      appointmentId: 'شناسه نوبت الزامی است'
    });
  });

  it('falls back to the supplied message for unknown errors', () => {
    expect(toTicketError(null, 'خطای جایگزین').message).toBe('خطای جایگزین');
  });
});
