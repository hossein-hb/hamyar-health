import { describe, it, expect, vi, beforeEach } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import AssessmentPage from './AssessmentPage';
import { apiRequest } from '../../services/apiClient';

vi.mock('../../services/apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

const assessment = (overrides: Record<string, unknown> = {}) => ({
  id: 77,
  text: 'از دیشب سرم درد می‌کند و سرگیجه دارم',
  suggestedSpecialty: { specialtyId: 4, name: 'مغز و اعصاب' },
  isEmergency: false,
  emergencyMessage: null,
  disclaimer: 'این نتیجه جایگزین معاینه پزشک نیست.',
  nextStepSuggestion: 'BOOK_APPOINTMENT',
  usefulnessRating: null,
  createdAt: '2026-12-18T20:00:00Z',
  ...overrides
});

const mockAssessmentWithFeedbackError = (feedbackError: unknown) => {
  mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
    if (url.startsWith('/assessments?') && !options?.method) {
      return {
        content: [assessment()],
        totalElements: 1,
        totalPages: 1,
        page: 0,
        size: 20
      } as never;
    }
    if (url === '/assessments/77' && !options?.method) {
      return assessment() as never;
    }
    if (url === '/assessments/77/feedback' && options?.method === 'POST') {
      throw feedbackError;
    }
    throw new Error(`unexpected request ${url}`);
  });
};

const openAssessmentAndSubmitFeedback = async () => {
  render(<AssessmentPage onNavigate={vi.fn()} />);
  await screen.findByText('مغز و اعصاب');
  fireEvent.click(screen.getByRole('button', { name: 'جزئیات' }));
  await waitFor(() => expect(screen.getByTestId('assessment-details')).toBeTruthy());

  fireEvent.click(screen.getByLabelText('امتیاز ۴'));
  fireEvent.click(screen.getByRole('button', { name: 'ثبت بازخورد' }));
  await screen.findByTestId('feedback-error');
  await waitFor(() =>
    expect((screen.getByRole('button', { name: 'ثبت بازخورد' }) as HTMLButtonElement).disabled).toBe(
      false
    )
  );
};

describe('AssessmentPage', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
  });

  it('submits symptoms and shows the recommended Persian specialty', async () => {
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url.startsWith('/assessments?') && !options?.method) {
        return { content: [], totalElements: 0, totalPages: 0, page: 0, size: 20 } as never;
      }
      if (url === '/assessments' && options?.method === 'POST') {
        return assessment() as never;
      }
      throw new Error(`unexpected request ${url}`);
    });

    render(<AssessmentPage onNavigate={vi.fn()} />);
    fireEvent.change(screen.getByRole('textbox'), {
      target: { value: 'از دیشب سرم درد می‌کند و سرگیجه دارم' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'دریافت پیشنهاد تخصص' }));

    await waitFor(() =>
      expect(screen.getByTestId('suggested-specialty').textContent).toContain(
        'تخصص پیشنهادی: مغز و اعصاب'
      )
    );
    expect(mockedApiRequest).toHaveBeenCalledWith('/assessments', {
      method: 'POST',
      body: { text: 'از دیشب سرم درد می‌کند و سرگیجه دارم' }
    });
  });

  it('shows a clear message instead of inventing a specialty for insufficient symptoms', async () => {
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url.startsWith('/assessments?') && !options?.method) {
        return { content: [], totalElements: 0, totalPages: 0, page: 0, size: 20 } as never;
      }
      if (url === '/assessments' && options?.method === 'POST') {
        return assessment({
          text: 'حالم خوب نیست',
          suggestedSpecialty: null,
          nextStepSuggestion: 'NONE'
        }) as never;
      }
      throw new Error(`unexpected request ${url}`);
    });

    render(<AssessmentPage onNavigate={vi.fn()} />);
    fireEvent.change(screen.getByRole('textbox'), {
      target: { value: 'حالم خوب نیست' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'دریافت پیشنهاد تخصص' }));

    await waitFor(() => expect(screen.getByTestId('no-specialty-message')).toBeTruthy());
    expect(screen.queryByTestId('suggested-specialty')).toBeNull();
  });

  it('retrieves and displays the persisted specialty from assessment history', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url.startsWith('/assessments?')) {
        return {
          content: [assessment()],
          totalElements: 1,
          totalPages: 1,
          page: 0,
          size: 20
        } as never;
      }
      if (url === '/assessments/77') {
        return assessment() as never;
      }
      throw new Error(`unexpected request ${url}`);
    });

    render(<AssessmentPage onNavigate={vi.fn()} />);
    await waitFor(() => expect(screen.getByText('مغز و اعصاب')).toBeTruthy());

    fireEvent.click(screen.getByRole('button', { name: 'جزئیات' }));
    await waitFor(() =>
      expect(screen.getByTestId('selected-specialty').textContent).toContain('تخصص: مغز و اعصاب')
    );
  });

  it('shows the persisted feedback rating in history without opening details', async () => {
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url.startsWith('/assessments?') && !options?.method) {
        return {
          content: [assessment({ usefulnessRating: 4 })],
          totalElements: 1,
          totalPages: 1,
          page: 0,
          size: 20
        } as never;
      }
      throw new Error(`unexpected request ${url}`);
    });

    render(<AssessmentPage onNavigate={vi.fn()} />);

    expect(await screen.findByLabelText('امتیاز بازخورد ۴ از ۵')).toBeTruthy();
    expect(screen.queryByTestId('assessment-details')).toBeNull();
  });

  it('does not render a feedback rating in history when usefulnessRating is null', async () => {
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url.startsWith('/assessments?') && !options?.method) {
        return {
          content: [assessment({ usefulnessRating: null })],
          totalElements: 1,
          totalPages: 1,
          page: 0,
          size: 20
        } as never;
      }
      throw new Error(`unexpected request ${url}`);
    });

    render(<AssessmentPage onNavigate={vi.fn()} />);

    await screen.findByText('مغز و اعصاب');
    expect(screen.queryByLabelText(/امتیاز بازخورد/)).toBeNull();
  });

  it('opens doctor discovery filtered by the recommended specialty', async () => {
    const onNavigate = vi.fn();
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url.startsWith('/assessments?') && !options?.method) {
        return { content: [], totalElements: 0, totalPages: 0, page: 0, size: 20 } as never;
      }
      if (url === '/assessments' && options?.method === 'POST') {
        return assessment() as never;
      }
      throw new Error(`unexpected request ${url}`);
    });

    render(<AssessmentPage onNavigate={onNavigate} />);
    fireEvent.change(screen.getByRole('textbox'), {
      target: { value: 'سردرد و سرگیجه' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'دریافت پیشنهاد تخصص' }));
    await waitFor(() => expect(screen.getByTestId('suggested-specialty')).toBeTruthy());

    fireEvent.click(screen.getByRole('button', { name: 'جستجو و رزرو نوبت پزشک' }));
    expect(onNavigate).toHaveBeenCalledWith('doctors-list', { specialtyId: 4 });
  });

  it('shows an error state when the analysis request fails', async () => {
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url.startsWith('/assessments?') && !options?.method) {
        return { content: [], totalElements: 0, totalPages: 0, page: 0, size: 20 } as never;
      }
      if (url === '/assessments' && options?.method === 'POST') {
        throw new Error('');
      }
      throw new Error(`unexpected request ${url}`);
    });

    render(<AssessmentPage onNavigate={vi.fn()} />);
    fireEvent.change(screen.getByRole('textbox'), {
      target: { value: 'سردرد' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'دریافت پیشنهاد تخصص' }));

    await waitFor(() => expect(screen.getByText('خطا در تحلیل علائم.')).toBeTruthy());
  });

  it('shows an error and no success message when feedback submission fails with 409 BIZ-004', async () => {
    mockAssessmentWithFeedbackError({
      status: 409,
      code: 'BIZ-004',
      message: 'برای این ارزیابی قبلاً بازخورد ثبت شده است'
    });

    await openAssessmentAndSubmitFeedback();

    const alert = await screen.findByTestId('feedback-error');
    expect(alert.textContent).toContain('برای این ارزیابی قبلاً بازخورد ثبت شده است');
    expect(screen.queryByTestId('feedback-success')).toBeNull();
  });

  it('shows the server error and no duplicate wording when feedback fails with 500 SRV-001', async () => {
    mockAssessmentWithFeedbackError({
      status: 500,
      code: 'SRV-001',
      message: 'خطای غیرمنتظره در سرور'
    });

    await openAssessmentAndSubmitFeedback();

    const alert = await screen.findByTestId('feedback-error');
    expect(alert.textContent).toContain('خطای غیرمنتظره در سرور');
    expect(alert.textContent).not.toContain('قبلاً');
    expect(screen.queryByTestId('feedback-success')).toBeNull();
  });

  it('shows a neutral error and no duplicate wording when feedback fails with a network error', async () => {
    mockAssessmentWithFeedbackError({
      status: 0,
      code: 'NET-001',
      message: 'ارتباط با سرور برقرار نشد. اتصال اینترنت یا وضعیت سرور را بررسی کنید.'
    });

    await openAssessmentAndSubmitFeedback();

    const alert = await screen.findByTestId('feedback-error');
    expect(alert.textContent).toContain('ارتباط با سرور برقرار نشد');
    expect(alert.textContent).not.toContain('قبلاً');
    expect(screen.queryByTestId('feedback-success')).toBeNull();
  });

  it('shows the validation error and no duplicate wording when feedback fails with 422 VAL-010', async () => {
    mockAssessmentWithFeedbackError({
      status: 422,
      code: 'VAL-010',
      message: 'اطلاعات ارسالی معتبر نیست',
      fieldErrors: []
    });

    await openAssessmentAndSubmitFeedback();

    const alert = await screen.findByTestId('feedback-error');
    expect(alert.textContent).toContain('اطلاعات ارسالی معتبر نیست');
    expect(alert.textContent).not.toContain('قبلاً');
    expect(screen.queryByTestId('feedback-success')).toBeNull();
  });

  it('renders the pager and requests the next page from the history endpoint', async () => {
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/assessments?page=0&size=20') {
        return {
          content: [assessment()],
          totalElements: 25,
          totalPages: 2,
          page: 0,
          size: 20
        } as never;
      }
      if (url === '/assessments?page=1&size=20') {
        return {
          content: [assessment({ id: 78, text: 'ارزیابی صفحه دوم' })],
          totalElements: 25,
          totalPages: 2,
          page: 1,
          size: 20
        } as never;
      }
      throw new Error(`unexpected request ${url}`);
    });

    render(<AssessmentPage onNavigate={vi.fn()} />);

    expect(await screen.findByRole('navigation', { name: 'صفحه‌بندی تاریخچه ارزیابی‌ها' })).toBeTruthy();
    expect(screen.getByText(/صفحه ۱ از ۲/)).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => expect(screen.getByText('ارزیابی صفحه دوم')).toBeTruthy());
    expect(mockedApiRequest).toHaveBeenCalledWith('/assessments?page=1&size=20');
  });

  it('resets to the first page after deleting an assessment', async () => {
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url === '/assessments?page=0&size=20') {
        return {
          content: [assessment()],
          totalElements: 25,
          totalPages: 2,
          page: 0,
          size: 20
        } as never;
      }
      if (url === '/assessments?page=1&size=20') {
        return {
          content: [assessment({ id: 78, text: 'ارزیابی صفحه دوم' })],
          totalElements: 25,
          totalPages: 2,
          page: 1,
          size: 20
        } as never;
      }
      if (url === '/assessments/78' && options?.method === 'DELETE') {
        return undefined as never;
      }
      throw new Error(`unexpected request ${url}`);
    });

    render(<AssessmentPage onNavigate={vi.fn()} />);
    await screen.findByRole('navigation', { name: 'صفحه‌بندی تاریخچه ارزیابی‌ها' });
    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));
    await screen.findByText('ارزیابی صفحه دوم');

    fireEvent.click(screen.getByRole('button', { name: 'حذف' }));

    await waitFor(() => {
      const urls = mockedApiRequest.mock.calls.map(([url]) => String(url));
      const lastHistoryUrl = urls.filter((url) => url.startsWith('/assessments?')).pop();
      expect(lastHistoryUrl).toBe('/assessments?page=0&size=20');
    });
  });

  it('shows a success message only after the feedback request resolves', async () => {
    mockedApiRequest.mockImplementation(async (url: string, options?: { method?: string }) => {
      if (url.startsWith('/assessments?') && !options?.method) {
        return {
          content: [assessment()],
          totalElements: 1,
          totalPages: 1,
          page: 0,
          size: 20
        } as never;
      }
      if (url === '/assessments/77' && !options?.method) {
        return assessment() as never;
      }
      if (url === '/assessments/77/feedback' && options?.method === 'POST') {
        return assessment({ usefulnessRating: 4 }) as never;
      }
      throw new Error(`unexpected request ${url}`);
    });

    render(<AssessmentPage onNavigate={vi.fn()} />);
    await screen.findByText('مغز و اعصاب');
    fireEvent.click(screen.getByRole('button', { name: 'جزئیات' }));
    await waitFor(() => expect(screen.getByTestId('assessment-details')).toBeTruthy());

    fireEvent.click(screen.getByLabelText('امتیاز ۴'));
    fireEvent.click(screen.getByRole('button', { name: 'ثبت بازخورد' }));

    expect(await screen.findByTestId('feedback-recorded')).toBeTruthy();
    expect(screen.queryByTestId('feedback-error')).toBeNull();
  });
});
