import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import ReviewForm from './ReviewForm';
import { apiRequest } from '../../services/apiClient';

vi.mock('../../services/apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

const createdReview = {
  id: 77,
  rating: 5,
  comment: null,
  createdAt: '2026-12-17T10:00:00Z'
};

const chooseRating = (value: number) => {
  fireEvent.click(screen.getByLabelText(`امتیاز ${value.toLocaleString('fa-IR')}`));
};

const typeComment = (value: string) => {
  fireEvent.change(screen.getByTestId('review-comment'), { target: { value } });
};

describe('ReviewForm', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
  });

  afterEach(() => {
    cleanup();
  });

  it('requires a rating before submission', async () => {
    render(<ReviewForm appointmentId={501} />);

    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    expect(await screen.findByTestId('rating-error')).toBeDefined();
    expect(screen.getByTestId('rating-error').textContent).toContain('انتخاب امتیاز الزامی است.');
    expect(mockedApiRequest).not.toHaveBeenCalled();
  });

  it('offers ratings from 1 to 5', async () => {
    mockedApiRequest.mockResolvedValue(createdReview as never);
    render(<ReviewForm appointmentId={501} />);

    for (let value = 1; value <= 5; value += 1) {
      expect(screen.getByLabelText(`امتیاز ${value.toLocaleString('fa-IR')}`)).toBeDefined();
    }
    expect(screen.queryByLabelText('امتیاز ۰')).toBeNull();
    expect(screen.queryByLabelText('امتیاز ۶')).toBeNull();

    chooseRating(3);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/review', {
        method: 'POST',
        body: { rating: 3 }
      });
    });
  });

  it('allows submitting without a comment and trims the comment when provided', async () => {
    mockedApiRequest.mockResolvedValue(createdReview as never);
    render(<ReviewForm appointmentId={501} />);

    chooseRating(5);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/review', {
        method: 'POST',
        body: { rating: 5 }
      });
    });
  });

  it('shows a character counter and rejects comments longer than 2000 characters', async () => {
    render(<ReviewForm appointmentId={501} />);

    expect(screen.getByText(/۰ \/ ۲۰۰۰/)).toBeDefined();

    chooseRating(4);
    typeComment('ا'.repeat(2001));

    expect(screen.getByText(/۲۰۰۱ \/ ۲۰۰۰/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    expect(
      await screen.findByText(/متن نظر نباید بیشتر از ۲۰۰۰ کاراکتر باشد/)
    ).toBeDefined();
    expect(mockedApiRequest).not.toHaveBeenCalled();
  });

  it('accepts a comment of exactly 2000 characters', async () => {
    mockedApiRequest.mockResolvedValue(createdReview as never);
    render(<ReviewForm appointmentId={501} />);

    chooseRating(4);
    const comment = 'ب'.repeat(2000);
    typeComment(comment);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/review', {
        method: 'POST',
        body: { rating: 4, comment }
      });
    });
  });

  it('disables submission while loading and prevents duplicate submissions', async () => {
    let release!: (value: unknown) => void;
    const gate = new Promise((resolve) => {
      release = resolve;
    });
    mockedApiRequest.mockImplementation(() => gate as never);

    render(<ReviewForm appointmentId={501} />);
    chooseRating(5);

    const button = screen.getByRole('button', { name: 'ثبت نظر' });
    fireEvent.click(button);
    fireEvent.click(button);
    fireEvent.click(screen.getByRole('button', { name: 'در حال ثبت...' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledTimes(1);
    });
    expect((screen.getByRole('button', { name: 'در حال ثبت...' }) as HTMLButtonElement).disabled).toBe(
      true
    );

    await act(async () => {
      release(createdReview);
    });
    expect(await screen.findByTestId('review-pending-approval')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledTimes(1);
  });

  it('shows a success message that states the review waits for administrator approval', async () => {
    mockedApiRequest.mockResolvedValue(createdReview as never);
    const onSuccess = vi.fn();
    render(<ReviewForm appointmentId={501} onSuccess={onSuccess} />);

    chooseRating(5);
    typeComment('عالی بود');
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    const pending = await screen.findByTestId('review-pending-approval');
    expect(pending.textContent).toContain('با موفقیت ثبت شد');
    expect(pending.textContent).toContain('تأیید مدیر');
    expect(pending.textContent).not.toContain('به‌صورت عمومی نمایش داده شد');
    expect(screen.queryByTestId('review-form')).toBeNull();
    expect(onSuccess).toHaveBeenCalledWith(createdReview);
  });

  it('handles 409 BIZ-001 as an already-reviewed appointment', async () => {
    mockedApiRequest.mockRejectedValue({
      status: 409,
      code: 'BIZ-001',
      message: 'برای این نوبت قبلاً نظر ثبت شده است.'
    });
    render(<ReviewForm appointmentId={501} />);

    chooseRating(5);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    const alert = await screen.findByTestId('review-already-submitted');
    expect(alert.textContent).toContain('برای این نوبت قبلاً نظر ثبت شده است');
    expect(screen.queryByTestId('review-form')).toBeNull();
  });

  it('handles 422 BIZ-010 when the appointment is not completed', async () => {
    mockedApiRequest.mockRejectedValue({
      status: 422,
      code: 'BIZ-010',
      message: 'Appointment is not completed'
    });
    render(<ReviewForm appointmentId={501} />);

    chooseRating(4);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    expect(
      await screen.findByText('ثبت نظر فقط برای نوبت تکمیل‌شده امکان‌پذیر است.')
    ).toBeDefined();
  });

  it('handles 404 RES-001 when the appointment is unavailable', async () => {
    mockedApiRequest.mockRejectedValue({
      status: 404,
      code: 'RES-001',
      message: 'Review not found'
    });
    render(<ReviewForm appointmentId={501} />);

    chooseRating(4);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    expect(
      await screen.findByText('این نوبت در دسترس نیست یا متعلق به حساب شما نیست.')
    ).toBeDefined();
  });

  it('shows field-level validation errors from 422 VAL-010', async () => {
    mockedApiRequest.mockRejectedValue({
      status: 422,
      code: 'VAL-010',
      message: 'خطای اعتبارسنجی',
      fieldErrors: [{ field: 'comment', message: 'متن نظر نامعتبر است.' }]
    });
    render(<ReviewForm appointmentId={501} />);

    chooseRating(4);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    expect(await screen.findByText(/متن نظر نامعتبر است\./)).toBeDefined();
  });

  it('shows a clear message on network errors', async () => {
    mockedApiRequest.mockRejectedValue({
      status: 0,
      code: 'NET-001',
      message: 'ارتباط با سرور برقرار نشد. اتصال اینترنت یا وضعیت سرور را بررسی کنید.'
    });
    render(<ReviewForm appointmentId={501} />);

    chooseRating(5);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    expect(await screen.findByRole('alert')).toBeDefined();
    expect(screen.getByRole('alert').textContent).toContain('ارتباط با سرور برقرار نشد');
    expect(screen.getByTestId('review-form')).toBeDefined();
  });

  it('shows an expired-session message for 401 AUTH-002', async () => {
    mockedApiRequest.mockRejectedValue({
      status: 401,
      code: 'AUTH-002',
      message: 'نشست کاربری منقضی شده است.'
    });
    render(<ReviewForm appointmentId={501} />);

    chooseRating(5);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    expect(await screen.findByRole('alert')).toBeDefined();
    expect(screen.getByRole('alert').textContent).toContain('نشست کاربری منقضی شده است');
  });
});
