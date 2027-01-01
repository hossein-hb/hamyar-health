import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import AdminAppointmentsPage from './AdminAppointmentsPage';
import { adminService } from '../../services/adminService';
import type { AppointmentSummary } from '../../services/appointmentService';

vi.mock('../../services/adminService', () => ({
  adminService: {
    listAppointments: vi.fn(),
    cancelAppointmentAsAdmin: vi.fn(),
    approveEmergencyExemption: vi.fn()
  }
}));

const mockedService = vi.mocked(adminService);

function setDesktop(desktop: boolean) {
  window.matchMedia = vi.fn().mockImplementation((query: string) => ({
    matches: desktop,
    media: query,
    onchange: null,
    addListener: vi.fn(),
    removeListener: vi.fn(),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    dispatchEvent: vi.fn()
  }));
}

const appointment: AppointmentSummary = {
  id: 501,
  status: 'CONFIRMED',
  sessionType: 'VIRTUAL',
  doctor: { id: 12, name: 'دکتر مریم احمدی', specialty: { id: 3, name: 'قلب' } },
  patient: { id: 41, name: 'سارا محمدی' },
  startAt: '2026-12-17T09:00:00Z',
  endAt: '2026-12-17T09:30:00Z',
  priceAmount: 400000,
  priceCurrency: 'IRT',
  paymentExpiresAt: null
};

const cancelledAppointment: AppointmentSummary = {
  ...appointment,
  id: 502,
  status: 'CANCELLED'
};

function pageOf(content: AppointmentSummary[], totalPages = 1) {
  return {
    content,
    page: 0,
    size: 10,
    totalElements: content.length,
    totalPages
  };
}

describe('AdminAppointmentsPage', () => {
  afterEach(() => {
    cleanup();
    vi.useRealTimers();
  });

  beforeEach(() => {
    vi.clearAllMocks();
    setDesktop(false);
    window.history.replaceState({}, '', '/admin/appointments');
    mockedService.listAppointments.mockResolvedValue(pageOf([appointment]));
  });

  it('renders mobile cards and sends status as an array with a Tehran day window', async () => {
    render(
      <AdminAppointmentsPage
        initialParams={{ status: 'CONFIRMED', patientId: '41', from: '2026-12-17', to: '2026-12-17' }}
      />
    );

    expect(await screen.findByText(/پزشک: دکتر مریم احمدی/)).toBeDefined();
    expect(screen.getByText('بیمار: سارا محمدی')).toBeDefined();
    expect(screen.getByText('نوبت #۵۰۱')).toBeDefined();
    expect(mockedService.listAppointments).toHaveBeenCalledWith(
      expect.objectContaining({
        status: ['CONFIRMED'],
        patientId: 41,
        from: '2026-12-16T20:30:00.000Z',
        to: '2026-12-17T20:30:00.000Z',
        page: 0,
        size: 10
      })
    );
    expect(window.location.search).toContain('status=CONFIRMED');
  });

  it('renders the desktop table for wide screens', async () => {
    setDesktop(true);
    render(<AdminAppointmentsPage onNavigate={vi.fn()} />);

    expect(await screen.findByRole('table')).toBeDefined();
    expect(screen.getByText('#۵۰۱')).toBeDefined();
    expect(screen.getByText('سارا محمدی')).toBeDefined();
    expect(screen.getByText('ویزیت مجازی')).toBeDefined();
  });

  it('resets the page to zero when a filter changes and debounces the patient id', async () => {
    render(<AdminAppointmentsPage initialParams={{ page: '2' }} />);
    await screen.findByText(/پزشک: دکتر مریم احمدی/);
    expect(mockedService.listAppointments).toHaveBeenLastCalledWith(
      expect.objectContaining({ page: 2 })
    );

    const statusSelect = screen.getByRole('combobox', { name: 'وضعیت' });
    fireEvent.mouseDown(statusSelect);
    fireEvent.click(await screen.findByRole('option', { name: 'لغوشده' }));

    await waitFor(() => {
      expect(mockedService.listAppointments).toHaveBeenLastCalledWith(
        expect.objectContaining({ status: ['CANCELLED'], page: 0 })
      );
    });

    fireEvent.change(screen.getByLabelText('شناسه بیمار'), {
      target: { value: '۴۱' }
    });

    await waitFor(
      () => {
        expect(mockedService.listAppointments).toHaveBeenLastCalledWith(
          expect.objectContaining({ patientId: 41, page: 0 })
        );
      },
      { timeout: 1500 }
    );
  });

  it('shows SimplePagination and requests the next page', async () => {
    mockedService.listAppointments.mockResolvedValue(pageOf([appointment], 3));
    render(<AdminAppointmentsPage onNavigate={vi.fn()} />);
    await screen.findByText(/پزشک: دکتر مریم احمدی/);

    expect(
      screen.getByRole('navigation', { name: 'صفحه‌بندی نوبت‌های ادمین' })
    ).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => {
      expect(mockedService.listAppointments).toHaveBeenLastCalledWith(
        expect.objectContaining({ page: 1 })
      );
    });
  });

  it('shows the empty state with a clear filters action when filters are active', async () => {
    mockedService.listAppointments.mockResolvedValue(pageOf([]));
    render(<AdminAppointmentsPage initialParams={{ status: 'CONFIRMED' }} onNavigate={vi.fn()} />);

    expect(await screen.findByText('نوبتی با این فیلترها یافت نشد')).toBeDefined();
    const clearButtons = screen.getAllByRole('button', { name: 'پاک‌کردن فیلترها' });
    fireEvent.click(clearButtons[clearButtons.length - 1]);

    await waitFor(() => {
      expect(mockedService.listAppointments).toHaveBeenLastCalledWith(
        expect.not.objectContaining({ status: ['CONFIRMED'] })
      );
    });
  });

  it('shows the error state and retries loading', async () => {
    mockedService.listAppointments
      .mockRejectedValueOnce({ status: 500, message: 'خطا در دریافت لیست نوبت‌ها.' })
      .mockResolvedValueOnce(pageOf([appointment]));

    render(<AdminAppointmentsPage onNavigate={vi.fn()} />);

    expect(await screen.findByText('خطا در دریافت لیست نوبت‌ها.')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: /تلاش مجدد/ }));
    expect(await screen.findByText(/پزشک: دکتر مریم احمدی/)).toBeDefined();
  });

  it('cancels an appointment after confirmation, sends the reason and reloads', async () => {
    mockedService.cancelAppointmentAsAdmin.mockResolvedValue({});
    render(<AdminAppointmentsPage onNavigate={vi.fn()} />);
    await screen.findByText(/پزشک: دکتر مریم احمدی/);

    fireEvent.click(screen.getByRole('button', { name: 'لغو نوبت' }));
    expect(await screen.findByRole('dialog')).toBeDefined();
    fireEvent.change(screen.getByLabelText('دلیل لغو (اختیاری)'), {
      target: { value: 'پزشک در دسترس نیست' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'تأیید لغو' }));

    await waitFor(() => {
      expect(mockedService.cancelAppointmentAsAdmin).toHaveBeenCalledWith(
        501,
        'پزشک در دسترس نیست'
      );
    });
    expect(await screen.findByText('نوبت با موفقیت لغو شد.')).toBeDefined();
    await waitFor(() => {
      expect(mockedService.listAppointments).toHaveBeenCalledTimes(2);
    });
  });

  it('shows the cancellation error returned by the API and does not reload the list', async () => {
    mockedService.cancelAppointmentAsAdmin.mockRejectedValue({
      status: 409,
      message: 'این نوبت قابل لغو نیست'
    });
    render(<AdminAppointmentsPage onNavigate={vi.fn()} />);
    await screen.findByText(/پزشک: دکتر مریم احمدی/);

    fireEvent.click(screen.getByRole('button', { name: 'لغو نوبت' }));
    expect(await screen.findByRole('dialog')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'تأیید لغو' }));

    expect(await screen.findByRole('alert')).toBeDefined();
    expect(screen.getByText('این نوبت قابل لغو نیست')).toBeDefined();
    expect(mockedService.listAppointments).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('hides cancellation actions for completed and expired appointments', async () => {
    mockedService.listAppointments.mockResolvedValue(
      pageOf([
        { ...appointment, id: 503, status: 'COMPLETED' },
        { ...appointment, id: 504, status: 'EXPIRED' }
      ])
    );
    render(<AdminAppointmentsPage onNavigate={vi.fn()} />);
    await screen.findByText(/نوبت #۵۰۳/);

    expect(screen.queryByRole('button', { name: 'لغو نوبت' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'معافیت اضطراری' })).toBeNull();
  });

  it('requires a reason before approving an emergency exemption and reloads after success', async () => {
    mockedService.listAppointments.mockResolvedValue(pageOf([cancelledAppointment]));
    mockedService.approveEmergencyExemption.mockResolvedValue({});
    render(<AdminAppointmentsPage onNavigate={vi.fn()} />);
    await screen.findByText(/پزشک: دکتر مریم احمدی/);

    fireEvent.click(screen.getByRole('button', { name: 'معافیت اضطراری' }));
    expect(await screen.findByRole('dialog')).toBeDefined();
    const confirmButton = screen.getByRole('button', {
      name: 'تأیید معافیت'
    }) as HTMLButtonElement;
    expect(confirmButton.disabled).toBe(true);

    fireEvent.change(screen.getByLabelText(/دلیل معافیت اضطراری/), {
      target: { value: 'لغو اضطراری پزشک' }
    });
    expect(confirmButton.disabled).toBe(false);
    fireEvent.click(confirmButton);

    await waitFor(() => {
      expect(mockedService.approveEmergencyExemption).toHaveBeenCalledWith(
        502,
        'لغو اضطراری پزشک'
      );
    });
    expect(await screen.findByText('معافیت لغو اضطراری با موفقیت ثبت شد.')).toBeDefined();
    await waitFor(() => {
      expect(mockedService.listAppointments).toHaveBeenCalledTimes(2);
    });
  });
});
