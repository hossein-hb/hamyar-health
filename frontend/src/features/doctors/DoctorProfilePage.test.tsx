import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import DoctorProfilePage from './DoctorProfilePage';
import { apiRequest } from '../../services/apiClient';

vi.mock('../../services/apiClient', () => ({ apiRequest: vi.fn() }));

const mockedApiRequest = vi.mocked(apiRequest);

const doctor = {
  id: 12,
  name: 'دکتر مریم احمدی',
  specialty: { id: 3, name: 'قلب' },
  bio: 'متخصص بیماری‌های قلب و عروق',
  clinicAddress: 'تهران، خیابان ولیعصر، پلاک ۱۰',
  inPersonFee: 600000,
  virtualFee: 400000,
  currency: 'IRT',
  ratingAverage: 4.5,
  ratingCount: 2
};

const approvedReview = {
  id: 901,
  rating: 5,
  comment: 'برخورد بسیار خوب و دقیق بود.',
  createdAt: '2026-12-16T09:00:00Z'
};

const reviewPage = (overrides: Record<string, unknown> = {}) => ({
  content: [approvedReview],
  page: 0,
  size: 5,
  totalElements: 1,
  totalPages: 1,
  ...overrides
});

const appointmentsPage = (content: unknown[] = [], overrides: Record<string, unknown> = {}) => ({
  content,
  page: 0,
  size: 100,
  totalElements: content.length,
  totalPages: 1,
  ...overrides
});

const completedAppointment = (id: number, doctorId: number, startAt: string) => ({
  id,
  doctor: { id: doctorId, name: 'دکتر مریم احمدی', specialty: { id: 3, name: 'قلب' } },
  startAt,
  endAt: startAt,
  sessionType: 'VIRTUAL',
  status: 'COMPLETED'
});

function deferred<T>() {
  let resolve!: (value: T) => void;
  let reject!: (reason?: unknown) => void;
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

interface BackendOptions {
  doctorProfile?: Record<string, unknown> | null;
  doctorError?: unknown;
  reviews?: Record<string, unknown>;
  reviewsError?: unknown;
  appointmentPages?: Record<number, Record<string, unknown>>;
  appointmentsPage?: Record<string, unknown>;
  appointmentsError?: unknown;
  appointmentPageErrors?: Record<number, unknown>;
  reviewResponse?: Record<string, unknown>;
  reviewError?: unknown;
  profileGate?: Promise<void>;
}

function mockBackend(options: BackendOptions = {}) {
  mockedApiRequest.mockImplementation(
    async (url: string, init?: { method?: string; body?: unknown }) => {
      const method = init?.method ?? 'GET';
      if (url === '/doctors/12' && method === 'GET') {
        if (options.profileGate) await options.profileGate;
        if (options.doctorError) return Promise.reject(options.doctorError);
        return (
          options.doctorProfile === undefined
            ? doctor
            : options.doctorProfile ?? { ...doctor, id: 99 }
        ) as never;
      }
      if (url.startsWith('/doctors/12/reviews') && method === 'GET') {
        if (options.reviewsError) return Promise.reject(options.reviewsError);
        if (url.includes('page=1')) {
          return reviewPage({
            content: [
              {
                id: 902,
                rating: 4,
                comment: 'نظر صفحه دوم',
                createdAt: '2026-12-15T09:00:00Z'
              }
            ],
            page: 1,
            totalElements: 6,
            totalPages: 2
          }) as never;
        }
        return (options.reviews ?? reviewPage()) as never;
      }
      if (url.startsWith('/appointments?') && method === 'GET') {
        if (options.appointmentsError) return Promise.reject(options.appointmentsError);
        const query = new URLSearchParams(url.split('?')[1] ?? '');
        const page = Number(query.get('page') ?? '0');
        if (options.appointmentPageErrors?.[page]) {
          return Promise.reject(options.appointmentPageErrors[page]);
        }
        if (options.appointmentPages) {
          return (
            options.appointmentPages[page] ??
            appointmentsPage([], { page, totalPages: 0, totalElements: 0 })
          ) as never;
        }
        return (
          options.appointmentsPage ?? appointmentsPage()
        ) as never;
      }
      if (/^\/appointments\/\d+\/review$/.test(url) && method === 'POST') {
        if (options.reviewError) return Promise.reject(options.reviewError);
        return (
          options.reviewResponse ?? {
            id: 77,
            rating: 5,
            comment: null,
            createdAt: '2026-12-17T10:00:00Z'
          }
        ) as never;
      }
      return {} as never;
    }
  );
}

const chooseRating = (value: number) => {
  fireEvent.click(screen.getByLabelText(`امتیاز ${value.toLocaleString('fa-IR')}`));
};

const baseMockForDoctorSwitch = (
  overrides: (url: string, init?: { method?: string; body?: unknown }) => Promise<unknown> | unknown = () => undefined
) => {
  mockedApiRequest.mockImplementation(
    async (url: string, init?: { method?: string; body?: unknown }) => {
      const custom = await overrides(url, init);
      if (custom !== undefined) return custom as never;
      if (url === '/doctors/12') return doctor as never;
      if (url === '/doctors/13') {
        return { ...doctor, id: 13, name: 'دکتر سیزده' } as never;
      }
      if (url.startsWith('/doctors/12/reviews')) return reviewPage() as never;
      if (url.startsWith('/doctors/13/reviews')) {
        return reviewPage({
          content: [
            {
              id: 913,
              rating: 5,
              comment: 'نظر پزشک سیزده',
              createdAt: '2026-12-17T08:00:00Z'
            }
          ]
        }) as never;
      }
      if (url.startsWith('/appointments?')) return appointmentsPage() as never;
      return {} as never;
    }
  );
};

describe('DoctorProfilePage', () => {
  beforeEach(() => {
    mockedApiRequest.mockReset();
  });

  afterEach(() => {
    cleanup();
  });

  it('loads the doctor profile and approved public reviews', async () => {
    mockBackend();
    render(<DoctorProfilePage doctorId={12} role="PATIENT" onNavigate={vi.fn()} />);

    expect((await screen.findByTestId('doctor-profile-name')).textContent).toBe(
      'دکتر مریم احمدی'
    );
    expect(screen.getByText('قلب')).toBeDefined();
    expect(screen.getByTestId('doctor-profile-bio').textContent).toContain(
      'متخصص بیماری‌های قلب و عروق'
    );
    expect(screen.getByTestId('doctor-profile-address').textContent).toContain(
      'تهران، خیابان ولیعصر، پلاک ۱۰'
    );
    expect(screen.getByTestId('doctor-profile-in-person-fee').textContent).toContain('۶۰۰٬۰۰۰');
    expect(screen.getByTestId('doctor-profile-virtual-fee').textContent).toContain('۴۰۰٬۰۰۰');
    expect(screen.getByTestId('doctor-rating-summary').textContent).toContain('از ۵');
    expect(screen.getByTestId('doctor-rating-summary').textContent).toContain('۲ نظر');

    const review = await screen.findByTestId('approved-review');
    expect(review.textContent).toContain(approvedReview.comment);
    expect(screen.getByText('نظرات تأییدشده')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/12/reviews?page=0&size=5');
  });

  it('shows an empty reviews state without a fabricated zero rating', async () => {
    mockBackend({
      doctorProfile: { ...doctor, ratingAverage: null, ratingCount: null },
      reviews: reviewPage({ content: [], totalElements: 0, totalPages: 0 })
    });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" onNavigate={vi.fn()} />);

    expect(await screen.findByTestId('doctor-no-rating')).toBeDefined();
    expect(screen.queryByTestId('doctor-rating-summary')).toBeNull();
    expect(await screen.findByText('هنوز نظری ثبت نشده است')).toBeDefined();
  });

  it('paginates approved reviews', async () => {
    mockBackend({
      reviews: reviewPage({ totalElements: 6, totalPages: 2 })
    });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" onNavigate={vi.fn()} />);

    expect((await screen.findByTestId('approved-review')).textContent).toContain(
      approvedReview.comment
    );
    const pagination = screen.getByTestId('reviews-pagination');
    fireEvent.click(within(pagination).getByRole('button', { name: /صفحه بعد/ }));

    expect(await screen.findByText('نظر صفحه دوم')).toBeDefined();
    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/12/reviews?page=1&size=5');
    });
  });

  it('shows a loading state while the profile loads', async () => {
    let release!: () => void;
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });
    mockBackend({ profileGate: gate });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    expect(screen.getByText('در حال دریافت پروفایل پزشک...')).toBeDefined();

    await act(async () => {
      release();
    });
    expect(await screen.findByTestId('doctor-profile-name')).toBeDefined();
  });

  it('shows an error state for the profile and retries', async () => {
    mockBackend({ doctorError: { status: 500, message: 'خطای سرور در دریافت پروفایل' } });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    expect(await screen.findByText('خطای سرور در دریافت پروفایل')).toBeDefined();

    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/doctors/12') return doctor as never;
      if (url.startsWith('/doctors/12/reviews')) return reviewPage() as never;
      if (url.startsWith('/appointments?')) return appointmentsPage() as never;
      return {} as never;
    });
    fireEvent.click(screen.getByRole('button', { name: 'تلاش مجدد' }));

    expect((await screen.findByTestId('doctor-profile-name')).textContent).toBe(
      'دکتر مریم احمدی'
    );
  });

  it('lets a patient with a completed appointment submit a review and shows pending approval', async () => {
    mockBackend({
      appointmentsPage: appointmentsPage([
        completedAppointment(501, 12, '2026-12-01T09:00:00Z')
      ])
    });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    expect(await screen.findByTestId('review-form')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledWith(expect.stringContaining('status=COMPLETED'));

    chooseRating(5);
    fireEvent.change(screen.getByTestId('review-comment'), {
      target: { value: 'خیلی راضی بودم' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    const pending = await screen.findByTestId('review-pending-approval');
    expect(pending.textContent).toContain('تأیید مدیر');
    expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/review', {
      method: 'POST',
      body: { rating: 5, comment: 'خیلی راضی بودم' }
    });
  });

  it('does not show the review form when the patient has no eligible completed appointment', async () => {
    mockBackend({
      appointmentsPage: appointmentsPage([
        completedAppointment(601, 13, '2026-12-01T09:00:00Z'),
        {
          ...completedAppointment(602, 12, '2026-12-02T09:00:00Z'),
          status: 'CANCELLED'
        }
      ])
    });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    expect(await screen.findByTestId('review-no-eligible-appointment')).toBeDefined();
    expect(screen.queryByTestId('review-form')).toBeNull();
  });

  it('lets the patient select between multiple completed appointments with this doctor', async () => {
    mockBackend({
      appointmentsPage: appointmentsPage([
        completedAppointment(501, 12, '2026-12-01T09:00:00Z'),
        completedAppointment(502, 12, '2026-12-03T10:00:00Z'),
        completedAppointment(603, 13, '2026-12-04T10:00:00Z')
      ])
    });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    const appointmentRadios = await screen.findAllByRole('radio', { name: /نوبت/ });
    expect(appointmentRadios).toHaveLength(2);

    fireEvent.click(appointmentRadios[1]);
    chooseRating(4);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));

    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/502/review', {
        method: 'POST',
        body: { rating: 4 }
      });
    });
    expect(await screen.findByTestId('review-pending-approval')).toBeDefined();
  });

  it('does not offer review submission to doctors or admins and does not fetch patient appointments', async () => {
    mockBackend();
    const doctorView = render(<DoctorProfilePage doctorId={12} role="DOCTOR" />);

    expect((await screen.findByTestId('doctor-profile-name')).textContent).toBe(
      'دکتر مریم احمدی'
    );
    expect(screen.queryByText('ثبت نظر و امتیاز')).toBeNull();
    expect(screen.queryByTestId('review-form')).toBeNull();
    expect(
      mockedApiRequest.mock.calls.some(([url]) => String(url).startsWith('/appointments?'))
    ).toBe(false);
    doctorView.unmount();
    cleanup();

    mockedApiRequest.mockClear();
    mockBackend();
    render(<DoctorProfilePage doctorId={12} role="ADMIN" />);
    expect((await screen.findByTestId('doctor-profile-name')).textContent).toBe(
      'دکتر مریم احمدی'
    );
    expect(screen.queryByText('ثبت نظر و امتیاز')).toBeNull();
    expect(screen.queryByTestId('review-form')).toBeNull();
    expect(
      mockedApiRequest.mock.calls.some(([url]) => String(url).startsWith('/appointments?'))
    ).toBe(false);
  });

  it('shows loading for the new doctor when doctorId changes while profile requests are pending', async () => {
    const profile12 = deferred<Record<string, unknown>>();
    const profile13 = deferred<Record<string, unknown>>();
    baseMockForDoctorSwitch((url) => {
      if (url === '/doctors/12') return profile12.promise;
      if (url === '/doctors/13') return profile13.promise;
      return undefined;
    });
    const view = render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    expect(screen.getByText('در حال دریافت پروفایل پزشک...')).toBeDefined();
    view.rerender(<DoctorProfilePage doctorId={13} role="PATIENT" />);
    expect(screen.getByText('در حال دریافت پروفایل پزشک...')).toBeDefined();
    expect(screen.queryByTestId('doctor-profile-name')).toBeNull();

    await act(async () => {
      profile13.resolve({ ...doctor, id: 13, name: 'دکتر سیزده' });
    });
    expect((await screen.findByTestId('doctor-profile-name')).textContent).toBe('دکتر سیزده');

    await act(async () => {
      profile12.resolve({ ...doctor, id: 12, name: 'دکتر دوازده' });
    });
    expect(screen.getByTestId('doctor-profile-name').textContent).toBe('دکتر سیزده');
    expect(screen.queryByText('دکتر دوازده')).toBeNull();
  });

  it('ignores an older profile response that resolves after the newer profile response', async () => {
    const profile12 = deferred<Record<string, unknown>>();
    const profile13 = deferred<Record<string, unknown>>();
    baseMockForDoctorSwitch((url) => {
      if (url === '/doctors/12') return profile12.promise;
      if (url === '/doctors/13') return profile13.promise;
      return undefined;
    });
    const view = render(<DoctorProfilePage doctorId={12} role="PATIENT" />);
    view.rerender(<DoctorProfilePage doctorId={13} role="PATIENT" />);

    await act(async () => {
      profile13.resolve({ ...doctor, id: 13, name: 'دکتر سیزده' });
    });
    expect((await screen.findByTestId('doctor-profile-name')).textContent).toBe('دکتر سیزده');

    await act(async () => {
      profile12.resolve({ ...doctor, id: 12, name: 'دکتر دوازده' });
    });
    expect(screen.getByTestId('doctor-profile-name').textContent).toBe('دکتر سیزده');
    expect(screen.queryByText('دکتر دوازده')).toBeNull();
  });

  it('ignores an older review page response that resolves after the newer doctor page response', async () => {
    const oldPage = deferred<Record<string, unknown>>();
    baseMockForDoctorSwitch((url) => {
      if (url.startsWith('/doctors/12/reviews')) {
        if (url.includes('page=1')) return oldPage.promise;
        return reviewPage({
          content: [
            {
              id: 901,
              rating: 5,
              comment: 'نظر پزشک دوازده',
              createdAt: '2026-12-16T09:00:00Z'
            }
          ],
          totalElements: 6,
          totalPages: 2
        });
      }
      return undefined;
    });
    const view = render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    expect(await screen.findByText('نظر پزشک دوازده')).toBeDefined();
    const pagination = screen.getByTestId('reviews-pagination');
    fireEvent.click(within(pagination).getByRole('button', { name: /صفحه بعد/ }));
    expect(screen.getByText('در حال دریافت نظرات...')).toBeDefined();

    view.rerender(<DoctorProfilePage doctorId={13} role="PATIENT" />);
    expect(await screen.findByText('نظر پزشک سیزده')).toBeDefined();

    await act(async () => {
      oldPage.resolve(
        reviewPage({
          content: [
            {
              id: 902,
              rating: 4,
              comment: 'نظر قدیمی صفحه دوم',
              createdAt: '2026-12-15T09:00:00Z'
            }
          ],
          page: 1,
          totalElements: 6,
          totalPages: 2
        })
      );
    });
    expect(screen.queryByText('نظر قدیمی صفحه دوم')).toBeNull();
    expect(screen.getByText('نظر پزشک سیزده')).toBeDefined();
  });

  it('resets review pagination when doctorId changes without requesting the old page for the new doctor', async () => {
    baseMockForDoctorSwitch((url) => {
      if (url.startsWith('/doctors/12/reviews')) {
        if (url.includes('page=1')) {
          return reviewPage({
            content: [
              {
                id: 902,
                rating: 4,
                comment: 'نظر صفحه دوم پزشک دوازده',
                createdAt: '2026-12-15T09:00:00Z'
              }
            ],
            page: 1,
            totalElements: 6,
            totalPages: 2
          });
        }
        return reviewPage({ totalElements: 6, totalPages: 2 });
      }
      if (url.startsWith('/doctors/13/reviews')) {
        return reviewPage({
          content: [
            {
              id: 913,
              rating: 5,
              comment: 'نظر پزشک سیزده',
              createdAt: '2026-12-17T08:00:00Z'
            }
          ],
          totalElements: 12,
          totalPages: 3
        });
      }
      return undefined;
    });
    const view = render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    expect((await screen.findByTestId('approved-review')).textContent).toContain(
      approvedReview.comment
    );
    fireEvent.click(within(screen.getByTestId('reviews-pagination')).getByRole('button', { name: /صفحه بعد/ }));
    expect(await screen.findByText('نظر صفحه دوم پزشک دوازده')).toBeDefined();

    mockedApiRequest.mockClear();
    view.rerender(<DoctorProfilePage doctorId={13} role="PATIENT" />);

    expect(await screen.findByText('نظر پزشک سیزده')).toBeDefined();
    expect(mockedApiRequest).toHaveBeenCalledWith('/doctors/13/reviews?page=0&size=5');
    expect(mockedApiRequest).not.toHaveBeenCalledWith('/doctors/13/reviews?page=1&size=5');
  });

  it('finds an eligible completed appointment on a page after the first page', async () => {
    mockBackend({
      appointmentPages: {
        0: appointmentsPage([completedAppointment(701, 13, '2026-12-05T09:00:00Z')], {
          page: 0,
          totalElements: 101,
          totalPages: 2
        }),
        1: appointmentsPage([completedAppointment(702, 12, '2026-11-01T09:00:00Z')], {
          page: 1,
          totalElements: 101,
          totalPages: 2
        })
      }
    });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    expect(await screen.findByTestId('review-form')).toBeDefined();
    expect(
      mockedApiRequest.mock.calls.some(([url]) => String(url).includes('page=0&'))
    ).toBe(true);
    expect(
      mockedApiRequest.mock.calls.some(([url]) => String(url).includes('page=1&'))
    ).toBe(true);

    chooseRating(5);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));
    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/702/review', {
        method: 'POST',
        body: { rating: 5 }
      });
    });
  });

  it('deduplicates the same appointment ID returned on a later page', async () => {
    mockBackend({
      appointmentPages: {
        0: appointmentsPage(
          [
            completedAppointment(501, 12, '2026-12-01T09:00:00Z'),
            completedAppointment(502, 12, '2026-12-03T10:00:00Z')
          ],
          { page: 0, totalElements: 3, totalPages: 2 }
        ),
        1: appointmentsPage([completedAppointment(501, 12, '2026-12-01T09:00:00Z')], {
          page: 1,
          totalElements: 3,
          totalPages: 2
        })
      }
    });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    const radios = await screen.findAllByRole('radio', { name: /نوبت/ });
    expect(radios).toHaveLength(2);
    expect((radios[0] as HTMLInputElement).checked).toBe(true);
    expect(
      mockedApiRequest.mock.calls.some(([url]) => String(url).includes('page=1&'))
    ).toBe(true);

    chooseRating(5);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));
    await waitFor(() => {
      expect(mockedApiRequest).toHaveBeenCalledWith('/appointments/501/review', {
        method: 'POST',
        body: { rating: 5 }
      });
    });
  });

  it('shows an error when loading a later appointment page fails instead of claiming no eligibility', async () => {
    mockBackend({
      appointmentPages: {
        0: appointmentsPage([completedAppointment(701, 13, '2026-12-05T09:00:00Z')], {
          page: 0,
          totalElements: 101,
          totalPages: 2
        })
      },
      appointmentPageErrors: {
        1: { status: 500, message: 'خطای دریافت صفحه دوم نوبت‌ها' }
      }
    });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    expect(await screen.findByText('خطای دریافت صفحه دوم نوبت‌ها')).toBeDefined();
    expect(screen.queryByTestId('review-no-eligible-appointment')).toBeNull();
    expect(screen.queryByTestId('review-form')).toBeNull();
  });

  it('keeps pending approval when switching away from and back to a submitted appointment', async () => {
    mockBackend({
      appointmentsPage: appointmentsPage([
        completedAppointment(501, 12, '2026-12-01T09:00:00Z'),
        completedAppointment(502, 12, '2026-12-03T10:00:00Z')
      ])
    });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    const radios = await screen.findAllByRole('radio', { name: /نوبت/ });
    expect(radios).toHaveLength(2);
    expect((radios[0] as HTMLInputElement).checked).toBe(true);

    chooseRating(5);
    fireEvent.click(screen.getByRole('button', { name: 'ثبت نظر' }));
    expect(await screen.findByTestId('review-pending-approval')).toBeDefined();
    expect(screen.queryByTestId('review-form')).toBeNull();

    fireEvent.click(radios[1]);
    expect(await screen.findByTestId('review-form')).toBeDefined();
    expect(screen.queryByTestId('review-pending-approval')).toBeNull();

    const updatedRadios = screen.getAllByRole('radio', { name: /نوبت/ });
    fireEvent.click(updatedRadios[0]);
    expect(await screen.findByTestId('review-pending-approval')).toBeDefined();
    expect(screen.queryByTestId('review-form')).toBeNull();
    expect(
      mockedApiRequest.mock.calls.filter(([url]) => /\/review$/.test(String(url)))
    ).toHaveLength(1);
  });

  it('shows a loading state while the review list loads', async () => {
    const reviewsGate = deferred<Record<string, unknown>>();
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/doctors/12') return doctor as never;
      if (url.startsWith('/doctors/12/reviews')) return reviewsGate.promise as never;
      if (url.startsWith('/appointments?')) return appointmentsPage() as never;
      return {} as never;
    });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    expect((await screen.findByTestId('doctor-profile-name')).textContent).toBe(
      'دکتر مریم احمدی'
    );
    expect(screen.getByText('در حال دریافت نظرات...')).toBeDefined();

    await act(async () => {
      reviewsGate.resolve(reviewPage());
    });
    expect((await screen.findByTestId('approved-review')).textContent).toContain(
      approvedReview.comment
    );
  });

  it('shows the review-list error state and retries', async () => {
    let reviewAttempts = 0;
    mockedApiRequest.mockImplementation(async (url: string) => {
      if (url === '/doctors/12') return doctor as never;
      if (url.startsWith('/doctors/12/reviews')) {
        reviewAttempts += 1;
        if (reviewAttempts === 1) {
          return Promise.reject({ status: 500, message: 'خطای دریافت نظرات' });
        }
        return reviewPage() as never;
      }
      if (url.startsWith('/appointments?')) return appointmentsPage() as never;
      return {} as never;
    });
    render(<DoctorProfilePage doctorId={12} role="PATIENT" />);

    expect(await screen.findByText('خطای دریافت نظرات')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'تلاش مجدد' }));

    expect((await screen.findByTestId('approved-review')).textContent).toContain(
      approvedReview.comment
    );
    expect(reviewAttempts).toBe(2);
  });
});
