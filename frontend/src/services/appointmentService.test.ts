import { describe, it, expect, vi, beforeEach } from 'vitest';
import { apiRequest } from './apiClient';
import { appointmentService, type DoctorReview, type PageResponse } from './appointmentService';

vi.mock('./apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

describe('appointmentService reviews', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
  });

  it('creates a review with POST /appointments/{id}/review and the correct body', async () => {
    const created: DoctorReview = {
      id: 77,
      rating: 5,
      comment: 'تجربه بسیار خوبی بود.',
      createdAt: '2026-12-17T10:00:00Z'
    };
    mockedApiRequest.mockResolvedValue(created as never);

    const result = await appointmentService.createReview(501, {
      rating: 5,
      comment: 'تجربه بسیار خوبی بود.'
    });

    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/review', {
      method: 'POST',
      body: { rating: 5, comment: 'تجربه بسیار خوبی بود.' }
    });
    expect(result).toEqual(created);
    expect(result.id).toBe(77);
    expect(result.createdAt).toBe('2026-12-17T10:00:00Z');
  });

  it('supports a rating-only review payload', async () => {
    mockedApiRequest.mockResolvedValue({
      id: 78,
      rating: 4,
      comment: null,
      createdAt: '2026-12-17T11:00:00Z'
    } as never);

    const result = await appointmentService.createReview(502, { rating: 4 });

    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/502/review', {
      method: 'POST',
      body: { rating: 4 }
    });
    expect(result.comment).toBeNull();
  });

  it('lists public doctor reviews with page and size parameters', async () => {
    const page: PageResponse<DoctorReview> = {
      content: [
        {
          id: 9,
          rating: 4,
          comment: 'خوب بود',
          createdAt: '2026-12-16T09:00:00Z'
        }
      ],
      page: 1,
      size: 5,
      totalElements: 6,
      totalPages: 2
    };
    mockedApiRequest.mockResolvedValue(page as never);

    const result = await appointmentService.listDoctorReviews(12, { page: 1, size: 5 });

    expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/12/reviews?page=1&size=5');
    expect(result).toEqual(page);
    expect(result.content[0].rating).toBe(4);
  });

  it('omits empty pagination parameters for doctor reviews', async () => {
    mockedApiRequest.mockResolvedValue({
      content: [],
      page: 0,
      size: 5,
      totalElements: 0,
      totalPages: 0
    } as never);

    await appointmentService.listDoctorReviews(12);

    expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/12/reviews');
  });

  it('adds page and size to the listMyAppointments query string', async () => {
    mockedApiRequest.mockResolvedValue({
      content: [],
      page: 1,
      size: 10,
      totalElements: 0,
      totalPages: 3
    } as never);

    await appointmentService.listMyAppointments({
      from: '2026-12-17T00:00:00.000Z',
      to: '2026-12-18T00:00:00.000Z',
      page: 1,
      size: 10
    });

    expect(mockedApiRequest).toHaveBeenCalledWith(
      '/appointments?from=2026-12-17T00%3A00%3A00.000Z&to=2026-12-18T00%3A00%3A00.000Z&page=1&size=10'
    );
  });

  it('adds page and size to the getDoctorOwnAppointments query string', async () => {
    mockedApiRequest.mockResolvedValue({
      content: [],
      page: 1,
      size: 10,
      totalElements: 0,
      totalPages: 3
    } as never);

    await appointmentService.getDoctorOwnAppointments({ page: 1, size: 10 });

    expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/me/appointments?page=1&size=10');
  });
});

describe('appointmentService session', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
  });

  it('reads the session contract with meeting.room from GET /appointments/{id}/session', async () => {
    const session = {
      sessionType: 'VIRTUAL' as const,
      joinUrl: 'https://8x8.vc/vpaas-magic-cookie-test-app/hamyar-test-room',
      meeting: {
        domain: '8x8.vc',
        appId: 'vpaas-magic-cookie-test-app',
        room: 'hamyar-test-room',
        token: 'signed-jaas-token',
        expiresAt: '2026-12-17T09:45:00.000Z'
      },
      startAt: '2026-12-17T09:00:00.000Z',
      endAt: '2026-12-17T09:30:00.000Z',
      status: 'CONFIRMED'
    };
    mockedApiRequest.mockResolvedValue(session as never);

    const result = await appointmentService.getSessionInfo(501);

    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session');
    expect(result.meeting?.room).toBe('hamyar-test-room');
    expect(result.meeting && 'roomName' in result.meeting).toBe(false);
  });

  it('updates the JaaS session link with PUT /appointments/{id}/session/link', async () => {
    mockedApiRequest.mockResolvedValue({} as never);

    await appointmentService.updateSessionLink(501, {
      joinUrl: 'https://8x8.vc/vpaas-magic-cookie-test-app/hamyar-test-room'
    });

    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session/link', {
      method: 'PUT',
      body: { joinUrl: 'https://8x8.vc/vpaas-magic-cookie-test-app/hamyar-test-room' }
    });
  });
});

describe('appointmentService fallback link', () => {
  const fallback = {
    appointmentId: 501,
    url: 'https://meet.google.com/abc-defg-hij',
    expiresAt: '2026-12-17T09:40:00.000Z'
  };

  beforeEach(() => {
    mockedApiRequest.mockReset();
  });

  it('reads the shared link with GET /appointments/{id}/session/fallback-link', async () => {
    mockedApiRequest.mockResolvedValue(fallback as never);

    const result = await appointmentService.getFallbackLink(501);

    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session/fallback-link');
    expect(mockedApiRequest.mock.calls[0]).toHaveLength(1);
    expect(result).toEqual(fallback);
    expect(result.appointmentId).toBe(501);
    expect(result.url).toBe('https://meet.google.com/abc-defg-hij');
    expect(result.expiresAt).toBe('2026-12-17T09:40:00.000Z');
  });

  it('uses the appointment id from the argument in the GET path', async () => {
    mockedApiRequest.mockResolvedValue({ ...fallback, appointmentId: 777 } as never);

    const result = await appointmentService.getFallbackLink(777);

    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/777/session/fallback-link');
    expect(result.appointmentId).toBe(777);
  });

  it('submits the link with PUT and the exact { url } body', async () => {
    mockedApiRequest.mockResolvedValue(fallback as never);

    const result = await appointmentService.submitFallbackLink(501, {
      url: 'https://meet.google.com/abc-defg-hij'
    });

    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session/fallback-link', {
      method: 'PUT',
      body: { url: 'https://meet.google.com/abc-defg-hij' }
    });
    expect(result).toEqual(fallback);
    expect(result.url).toBe('https://meet.google.com/abc-defg-hij');
  });

  it('sends no extra body fields when the request object carries more keys', async () => {
    mockedApiRequest.mockResolvedValue(fallback as never);

    await appointmentService.submitFallbackLink(501, {
      url: 'https://meet.google.com/abc-defg-hij',
      ignored: 'value'
    } as never);

    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/session/fallback-link', {
      method: 'PUT',
      body: { url: 'https://meet.google.com/abc-defg-hij' }
    });
  });

  it('propagates the apiRequest error unchanged for both endpoints', async () => {
    const conflict = Object.assign(new Error('لینک جایگزین معتبری برای این نوبت وجود دارد'), {
      status: 409,
      code: 'BIZ-004'
    });
    mockedApiRequest.mockRejectedValue(conflict);

    await expect(appointmentService.getFallbackLink(501)).rejects.toBe(conflict);
    await expect(
      appointmentService.submitFallbackLink(501, { url: 'https://meet.google.com/abc-defg-hij' })
    ).rejects.toBe(conflict);
  });
});
