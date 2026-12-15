import { describe, it, expect, vi, beforeEach } from 'vitest';
import { apiRequest } from './apiClient';
import { adminTicketService, isTicketConflict } from './adminTicketService';

vi.mock('./apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

describe('adminTicketService', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
    mockedApiRequest.mockResolvedValue({} as never);
  });

  it('builds the admin list query with every active filter', async () => {
    await adminTicketService.list({
      status: 'OPEN',
      category: 'WALLET_TRANSACTION',
      issueType: 'FAILED_WITHDRAWAL',
      userRole: 'PATIENT',
      priority: 'HIGH',
      assignedToMe: true,
      unassigned: false,
      q: '  برداشت  ',
      sort: 'oldest',
      page: 2,
      size: 10
    });

    expect(mockedApiRequest).toHaveBeenCalledWith(
      '/admin/tickets?status=OPEN&category=WALLET_TRANSACTION&issueType=FAILED_WITHDRAWAL&userRole=PATIENT&priority=HIGH&assignedToMe=true&q=%D8%A8%D8%B1%D8%AF%D8%A7%D8%B4%D8%AA&sort=oldest&page=2&size=10'
    );
  });

  it('omits inactive booleans, empty search and undefined filters', async () => {
    await adminTicketService.list({ page: 0, size: 20 });

    expect(mockedApiRequest).toHaveBeenCalledWith('/admin/tickets?page=0&size=20');
  });

  it('adds unassigned only when true', async () => {
    await adminTicketService.list({ unassigned: true, assignedToMe: false });

    expect(mockedApiRequest).toHaveBeenCalledWith('/admin/tickets?unassigned=true');
  });

  it('loads stats and one ticket detail from admin endpoints', async () => {
    await adminTicketService.stats();
    expect(mockedApiRequest).toHaveBeenCalledWith('/admin/tickets/stats');

    await adminTicketService.detail(71);
    expect(mockedApiRequest).toHaveBeenCalledWith('/admin/tickets/71');
  });

  it('sends status with a trimmed note and omits an empty note', async () => {
    await adminTicketService.updateStatus(71, { status: 'RESOLVED', note: '  حل شد  ' });
    expect(mockedApiRequest).toHaveBeenCalledWith('/admin/tickets/71/status', {
      method: 'PATCH',
      body: { status: 'RESOLVED', note: '  حل شد  ' }
    });

    mockedApiRequest.mockClear();
    await adminTicketService.updateStatus(71, { status: 'IN_REVIEW', note: '   ' });
    expect(mockedApiRequest).toHaveBeenCalledWith('/admin/tickets/71/status', {
      method: 'PATCH',
      body: { status: 'IN_REVIEW' }
    });
  });

  it('updates priority including null to clear it, and posts replies', async () => {
    await adminTicketService.updatePriority(71, 'HIGH');
    expect(mockedApiRequest).toHaveBeenCalledWith('/admin/tickets/71/priority', {
      method: 'PATCH',
      body: { priority: 'HIGH' }
    });

    mockedApiRequest.mockClear();
    await adminTicketService.updatePriority(71, null);
    expect(mockedApiRequest).toHaveBeenCalledWith('/admin/tickets/71/priority', {
      method: 'PATCH',
      body: { priority: null }
    });

    mockedApiRequest.mockClear();
    await adminTicketService.reply(71, 'پاسخ ادمین');
    expect(mockedApiRequest).toHaveBeenCalledWith('/admin/tickets/71/messages', {
      method: 'POST',
      body: { message: 'پاسخ ادمین' }
    });
  });

  it('detects a 409 BIZ-004 conflict without treating other errors as conflicts', () => {
    expect(isTicketConflict({ status: 409, code: 'BIZ-004' })).toBe(true);
    expect(isTicketConflict({ status: 409, code: 'BIZ-001' })).toBe(false);
    expect(isTicketConflict({ status: 422, code: 'VAL-010' })).toBe(false);
    expect(isTicketConflict(null)).toBe(false);
  });
});
