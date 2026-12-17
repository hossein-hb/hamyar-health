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
});
