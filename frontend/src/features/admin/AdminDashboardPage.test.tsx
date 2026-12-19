import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup, within } from '@testing-library/react';
import AdminDashboardPage from './AdminDashboardPage';
import { adminService, type AdminReviewItem } from '../../services/adminService';

vi.mock('../../services/adminService', () => ({
  adminService: {
    listDoctors: vi.fn(),
    verifyDoctor: vi.fn(),
    rejectDoctor: vi.fn(),
    updateUserStatus: vi.fn(),
    listReviews: vi.fn(),
    getReview: vi.fn(),
    approveReview: vi.fn(),
    rejectReview: vi.fn(),
    createSpecialty: vi.fn(),
    updateSpecialty: vi.fn(),
    listAssessmentScenarios: vi.fn(),
  }
}));

const mockedService = vi.mocked(adminService);

const pageOf = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 50,
  totalElements: content.length,
  totalPages: content.length > 0 ? 1 : 0
});

const pendingReview: AdminReviewItem = {
  id: 77,
  appointmentId: 501,
  doctorId: 12,
  doctorName: 'دکتر مریم احمدی',
  patientId: 41,
  patientName: 'سارا محمدی',
  rating: 5,
  comment: 'برخورد بسیار خوب و توضیحات کامل بود.',
  moderationStatus: 'PENDING',
  createdAt: '2026-12-18T10:00:00Z',
  moderatedAt: null,
  moderatorId: null,
  moderatorName: null
};

const approvedReview: AdminReviewItem = {
  ...pendingReview,
  moderationStatus: 'APPROVED',
  moderatedAt: '2026-12-18T11:00:00Z',
  moderatorId: 1,
  moderatorName: 'مدیر سامانه'
};

const rejectedReview: AdminReviewItem = {
  ...pendingReview,
  moderationStatus: 'REJECTED',
  moderatedAt: '2026-12-18T11:30:00Z',
  moderatorId: 1,
  moderatorName: 'مدیر سامانه'
};

async function openReviewsTab() {
  fireEvent.click(screen.getByRole('tab', { name: 'تأیید نظرات' }));
  await screen.findByRole('button', { name: 'همه' });
}

describe('AdminDashboardPage review moderation', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockedService.listDoctors.mockResolvedValue(pageOf([]));
    mockedService.listReviews.mockResolvedValue(pageOf([pendingReview]));
  });

  afterEach(cleanup);

  it('defaults to pending reviews and shows the Persian status label', async () => {
    render(<AdminDashboardPage />);
    await openReviewsTab();

    await waitFor(() => {
      expect(mockedService.listReviews).toHaveBeenCalledWith({ status: 'PENDING', size: 50 });
    });
    const card = await screen.findByTestId('review-card-77');
    expect(within(card).getByText('در انتظار بررسی')).toBeDefined();
    expect(within(card).getByText('پزشک: دکتر مریم احمدی (شناسه 12) — نویسنده: سارا محمدی (شناسه 41)')).toBeDefined();
    expect(within(card).getByText('امتیاز: 5 از ۵')).toBeDefined();
  });

  it('opens complete review details for the admin', async () => {
    mockedService.getReview.mockResolvedValue(approvedReview);
    render(<AdminDashboardPage />);
    await openReviewsTab();
    const card = await screen.findByTestId('review-card-77');

    fireEvent.click(within(card).getByRole('button', { name: 'مشاهده جزئیات' }));

    const dialog = await screen.findByRole('dialog');
    await waitFor(() => {
      expect(mockedService.getReview).toHaveBeenCalledWith(77);
    });
    expect(within(dialog).getByText('شناسه نظر: 77')).toBeDefined();
    expect(
      within(dialog).getByText('متن نظر: برخورد بسیار خوب و توضیحات کامل بود.')
    ).toBeDefined();
    expect(within(dialog).getByText('امتیاز: 5 از ۵')).toBeDefined();
    expect(within(dialog).getByText('پزشک: دکتر مریم احمدی (شناسه 12)')).toBeDefined();
    expect(within(dialog).getByText('نویسنده: سارا محمدی (شناسه 41)')).toBeDefined();
    expect(within(dialog).getByText('تأیید شده')).toBeDefined();
    expect(within(dialog).getByText(/تاریخ ثبت:/)).toBeDefined();
    expect(within(dialog).getByText(/تاریخ بررسی:/)).toBeDefined();
    expect(within(dialog).getByText('بررسی‌کننده: مدیر سامانه (شناسه 1)')).toBeDefined();
  });

  it('filters by all, approved and rejected statuses', async () => {
    mockedService.listReviews.mockResolvedValue(pageOf([]));
    render(<AdminDashboardPage />);
    await openReviewsTab();
    await waitFor(() => {
      expect(mockedService.listReviews).toHaveBeenCalledWith({ status: 'PENDING', size: 50 });
    });

    fireEvent.click(screen.getByRole('button', { name: 'تأیید شده' }));
    await waitFor(() => {
      expect(mockedService.listReviews).toHaveBeenCalledWith({ status: 'APPROVED', size: 50 });
    });

    fireEvent.click(screen.getByRole('button', { name: 'رد شده' }));
    await waitFor(() => {
      expect(mockedService.listReviews).toHaveBeenCalledWith({ status: 'REJECTED', size: 50 });
    });

    fireEvent.click(screen.getByRole('button', { name: 'همه' }));
    await waitFor(() => {
      const calls = mockedService.listReviews.mock.calls;
      const lastCall = calls[calls.length - 1]?.[0];
      expect(lastCall?.size).toBe(50);
      expect(lastCall?.status).toBeUndefined();
    });
  });

  it('removes an approved review from the pending queue after approval', async () => {
    mockedService.approveReview.mockResolvedValue(approvedReview);
    mockedService.listReviews
      .mockResolvedValueOnce(pageOf([pendingReview]))
      .mockResolvedValueOnce(pageOf([]));
    render(<AdminDashboardPage />);
    await openReviewsTab();
    const card = await screen.findByTestId('review-card-77');

    fireEvent.click(within(card).getByRole('button', { name: 'تأیید' }));

    await waitFor(() => {
      expect(mockedService.approveReview).toHaveBeenCalledWith(77);
    });
    await waitFor(() => {
      expect(mockedService.listReviews).toHaveBeenCalledTimes(2);
    });
    expect(mockedService.listReviews).toHaveBeenLastCalledWith({ status: 'PENDING', size: 50 });
    expect(await screen.findByText('نظری در این وضعیت یافت نشد')).toBeDefined();
    expect(screen.queryByTestId('review-card-77')).toBeNull();
  });

  it('keeps an approved review visible with its updated status in the all-reviews view', async () => {
    mockedService.approveReview.mockResolvedValue(approvedReview);
    mockedService.listReviews
      .mockResolvedValueOnce(pageOf([]))
      .mockResolvedValueOnce(pageOf([pendingReview]))
      .mockResolvedValueOnce(pageOf([approvedReview]));
    render(<AdminDashboardPage />);
    await openReviewsTab();

    fireEvent.click(screen.getByRole('button', { name: 'همه' }));
    const card = await screen.findByTestId('review-card-77');
    expect(within(card).getByText('در انتظار بررسی')).toBeDefined();

    fireEvent.click(within(card).getByRole('button', { name: 'تأیید' }));

    await waitFor(() => {
      expect(mockedService.approveReview).toHaveBeenCalledWith(77);
    });
    const updatedCard = await screen.findByTestId('review-card-77');
    expect(within(updatedCard).getByText('تأیید شده')).toBeDefined();
    expect(within(updatedCard).queryByRole('button', { name: 'تأیید' })).toBeNull();
  });

  it('rejects a pending review and refreshes the pending queue', async () => {
    mockedService.rejectReview.mockResolvedValue(rejectedReview);
    mockedService.listReviews
      .mockResolvedValueOnce(pageOf([pendingReview]))
      .mockResolvedValueOnce(pageOf([]));
    render(<AdminDashboardPage />);
    await openReviewsTab();
    const card = await screen.findByTestId('review-card-77');

    fireEvent.click(within(card).getByRole('button', { name: 'رد' }));

    await waitFor(() => {
      expect(mockedService.rejectReview).toHaveBeenCalledWith(77);
    });
    await waitFor(() => {
      expect(mockedService.listReviews).toHaveBeenCalledTimes(2);
    });
    expect(await screen.findByText('نظر بیمار رد شد.')).toBeDefined();
    expect(screen.queryByTestId('review-card-77')).toBeNull();
  });

  it('shows the rejected label and hides moderation actions for rejected reviews', async () => {
    mockedService.listReviews.mockResolvedValue(pageOf([rejectedReview]));
    render(<AdminDashboardPage />);
    await openReviewsTab();

    fireEvent.click(screen.getByRole('button', { name: 'رد شده' }));
    const card = await screen.findByTestId('review-card-77');
    expect(within(card).getByText('رد شده')).toBeDefined();
    expect(within(card).queryByRole('button', { name: 'تأیید' })).toBeNull();
    expect(within(card).queryByRole('button', { name: 'رد' })).toBeNull();
  });
});
