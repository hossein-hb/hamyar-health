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
    getCommissionPolicy: vi.fn(),
    createCommissionPolicy: vi.fn()
  }
}));

const mockedService = vi.mocked(adminService);

const pageOf = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 20,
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
      expect(mockedService.listReviews).toHaveBeenCalledWith({ status: 'PENDING', page: 0, size: 20 });
    });
    const card = await screen.findByTestId('review-card-77');
    expect(within(card).getByText('در انتظار بررسی')).toBeDefined();
    expect(within(card).getByText('پزشک: دکتر مریم احمدی (شناسه ۱۲) — نویسنده: سارا محمدی (شناسه ۴۱)')).toBeDefined();
    expect(within(card).getByText('امتیاز: ۵ از ۵')).toBeDefined();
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
    expect(within(dialog).getByText('شناسه نظر: ۷۷')).toBeDefined();
    expect(
      within(dialog).getByText('متن نظر: برخورد بسیار خوب و توضیحات کامل بود.')
    ).toBeDefined();
    expect(within(dialog).getByText('امتیاز: ۵ از ۵')).toBeDefined();
    expect(within(dialog).getByText('پزشک: دکتر مریم احمدی (شناسه ۱۲)')).toBeDefined();
    expect(within(dialog).getByText('نویسنده: سارا محمدی (شناسه ۴۱)')).toBeDefined();
    expect(within(dialog).getByText('تأیید شده')).toBeDefined();
    expect(within(dialog).getByText(/تاریخ ثبت:/)).toBeDefined();
    expect(within(dialog).getByText(/تاریخ بررسی:/)).toBeDefined();
    expect(within(dialog).getByText('بررسی‌کننده: مدیر سامانه (شناسه ۱)')).toBeDefined();
  });

  it('filters by all, approved and rejected statuses', async () => {
    mockedService.listReviews.mockResolvedValue(pageOf([]));
    render(<AdminDashboardPage />);
    await openReviewsTab();
    await waitFor(() => {
      expect(mockedService.listReviews).toHaveBeenCalledWith({ status: 'PENDING', page: 0, size: 20 });
    });

    fireEvent.click(screen.getByRole('button', { name: 'تأیید شده' }));
    await waitFor(() => {
      expect(mockedService.listReviews).toHaveBeenCalledWith({ status: 'APPROVED', page: 0, size: 20 });
    });

    fireEvent.click(screen.getByRole('button', { name: 'رد شده' }));
    await waitFor(() => {
      expect(mockedService.listReviews).toHaveBeenCalledWith({ status: 'REJECTED', page: 0, size: 20 });
    });

    fireEvent.click(screen.getByRole('button', { name: 'همه' }));
    await waitFor(() => {
      const calls = mockedService.listReviews.mock.calls;
      const lastCall = calls[calls.length - 1]?.[0];
      expect(lastCall?.page).toBe(0);
      expect(lastCall?.size).toBe(20);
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
    expect(mockedService.listReviews).toHaveBeenLastCalledWith({ status: 'PENDING', page: 0, size: 20 });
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

  it('renders the doctors pager and requests the next page', async () => {
    mockedService.listDoctors.mockResolvedValue({
      content: [
        { id: 12, name: 'دکتر مریم احمدی', specialty: { id: 3, name: 'قلب' }, licenseNumber: '12345' }
      ],
      page: 0,
      size: 20,
      totalElements: 25,
      totalPages: 2
    });
    render(<AdminDashboardPage />);

    expect(await screen.findByRole('navigation', { name: 'صفحه‌بندی پزشکان' })).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => {
      expect(mockedService.listDoctors).toHaveBeenCalledWith({
        status: 'PENDING',
        page: 1,
        size: 20
      });
    });
  });

  it('resets the doctors page to zero when the status filter changes', async () => {
    mockedService.listDoctors.mockResolvedValue({
      content: [
        { id: 12, name: 'دکتر مریم احمدی', specialty: { id: 3, name: 'قلب' }, licenseNumber: '12345' }
      ],
      page: 0,
      size: 20,
      totalElements: 25,
      totalPages: 2
    });
    render(<AdminDashboardPage />);

    await screen.findByRole('navigation', { name: 'صفحه‌بندی پزشکان' });
    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));
    await waitFor(() => {
      expect(mockedService.listDoctors).toHaveBeenCalledWith({
        status: 'PENDING',
        page: 1,
        size: 20
      });
    });

    fireEvent.click(screen.getByRole('button', { name: 'تأییدشده' }));

    await waitFor(() => {
      expect(mockedService.listDoctors).toHaveBeenCalledWith({
        status: 'VERIFIED',
        page: 0,
        size: 20
      });
    });
  });

  it('renders the reviews pager and requests the next page', async () => {
    mockedService.listReviews.mockResolvedValue({
      content: [pendingReview],
      page: 0,
      size: 20,
      totalElements: 25,
      totalPages: 2
    });
    render(<AdminDashboardPage />);
    await openReviewsTab();

    expect(await screen.findByRole('navigation', { name: 'صفحه‌بندی نظرات' })).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => {
      expect(mockedService.listReviews).toHaveBeenCalledWith({
        status: 'PENDING',
        page: 1,
        size: 20
      });
    });
  });

  it('resets the reviews page to zero when the status filter changes', async () => {
    mockedService.listReviews.mockResolvedValue({
      content: [pendingReview],
      page: 0,
      size: 20,
      totalElements: 25,
      totalPages: 2
    });
    render(<AdminDashboardPage />);
    await openReviewsTab();

    await screen.findByRole('navigation', { name: 'صفحه‌بندی نظرات' });
    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));
    await waitFor(() => {
      expect(mockedService.listReviews).toHaveBeenCalledWith({
        status: 'PENDING',
        page: 1,
        size: 20
      });
    });

    fireEvent.click(screen.getByRole('button', { name: 'تأیید شده' }));

    await waitFor(() => {
      expect(mockedService.listReviews).toHaveBeenCalledWith({
        status: 'APPROVED',
        page: 0,
        size: 20
      });
    });
  });

  it('shows the active commission policy and its version', async () => {
    mockedService.getCommissionPolicy.mockResolvedValue({
      id: 1,
      version: 3,
      rate: '10.00',
      active: true,
      createdAt: '2026-12-18T12:00:00Z'
    });
    render(<AdminDashboardPage />);

    fireEvent.click(screen.getByRole('tab', { name: 'سیاست کارمزد' }));

    expect(await screen.findByText('سیاست کارمزد فعال')).toBeDefined();
    expect(screen.getByText('نسخه: ۳')).toBeDefined();
    expect(screen.getByText('درصد کارمزد پلتفرم: ۱۰٪')).toBeDefined();
    expect(mockedService.getCommissionPolicy).toHaveBeenCalledTimes(1);
  });

  it('treats a 404 as no active policy and creates a new active version', async () => {
    mockedService.getCommissionPolicy.mockRejectedValue({ status: 404, message: 'یافت نشد' });
    mockedService.createCommissionPolicy.mockResolvedValue({
      id: 2,
      version: 1,
      rate: '9.50',
      active: true,
      createdAt: '2026-12-18T12:00:00Z'
    });
    render(<AdminDashboardPage />);

    fireEvent.click(screen.getByRole('tab', { name: 'سیاست کارمزد' }));
    expect(
      await screen.findByText(/هنوز سیاست کارمزد فعالی ثبت نشده است/)
    ).toBeDefined();

    fireEvent.change(screen.getByLabelText(/درصد کارمزد پلتفرم/), {
      target: { value: '9.5' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ثبت و فعال‌سازی نسخه جدید' }));

    await waitFor(() => {
      expect(mockedService.createCommissionPolicy).toHaveBeenCalledWith('9.5');
    });
    expect(await screen.findByText('سیاست کارمزد فعال')).toBeDefined();
    expect(screen.getByText('نسخه: ۱')).toBeDefined();
    expect(screen.getByText('درصد کارمزد پلتفرم: ۹٫۵٪')).toBeDefined();
    expect(await screen.findByText('سیاست کارمزد جدید ثبت و فعال شد.')).toBeDefined();
  });

  it('shows a domain validation error when the commission rate is rejected', async () => {
    mockedService.getCommissionPolicy.mockRejectedValue({ status: 404, message: 'یافت نشد' });
    mockedService.createCommissionPolicy.mockRejectedValue({
      status: 422,
      code: 'BIZ-010',
      message: 'درصد کارمزد باید از صفر تا کمتر از صد باشد'
    });
    render(<AdminDashboardPage />);

    fireEvent.click(screen.getByRole('tab', { name: 'سیاست کارمزد' }));
    await screen.findByText(/هنوز سیاست کارمزد فعالی ثبت نشده است/);
    fireEvent.change(screen.getByLabelText(/درصد کارمزد پلتفرم/), {
      target: { value: '100' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ثبت و فعال‌سازی نسخه جدید' }));

    expect(
      await screen.findByText('درصد کارمزد باید از صفر تا کمتر از صد باشد')
    ).toBeDefined();
    expect(screen.queryByText('سیاست کارمزد فعال')).toBeNull();
  });
});
