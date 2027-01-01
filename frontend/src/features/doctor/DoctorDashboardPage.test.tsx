import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import DoctorDashboardPage from './DoctorDashboardPage';
import {
  appointmentService,
  type AppointmentSummary,
  type AvailabilitySlot,
  type SavedAddress
} from '../../services/appointmentService';
import type { PageEnvelope } from '../../services/pagination';
import { dateKeyToJalali, formatJalaliDate, todayDateKey } from '../../utils/jalali';

const appointmentsPage: PageEnvelope<AppointmentSummary> = {
  content: [
    {
      id: 501,
      status: 'CONFIRMED',
      sessionType: 'VIRTUAL',
      startAt: '2026-12-17T09:00:00.000Z',
      endAt: '2026-12-17T09:30:00.000Z',
      patient: { id: 42, name: 'سارا محمدی' }
    }
  ],
  totalElements: 1,
  totalPages: 1,
  page: 0,
  size: 20
};

const slotsPage = (
  content: AvailabilitySlot[] = [],
  totalPages = 1
): PageEnvelope<AvailabilitySlot> => ({
  content,
  page: 0,
  size: 20,
  totalElements: content.length,
  totalPages
});

const inPersonSlot: AvailabilitySlot = {
  id: 77,
  startAt: '2027-01-02T09:00:00.000Z',
  endAt: '2027-01-02T09:30:00.000Z',
  sessionType: 'IN_PERSON',
  locationAddress: 'تهران، ولیعصر، پلاک ۱۰'
};

const savedAddresses: SavedAddress[] = [
  {
    id: 7,
    label: 'مطب اصلی',
    isPrimary: true,
    cityId: 12,
    province: 'تهران',
    city: 'تهران',
    district: 'ونک',
    addressLine: 'خیابان ولیعصر، پلاک ۱۰'
  },
  {
    id: 8,
    label: 'مطب دوم',
    isPrimary: false,
    cityId: 12,
    province: 'تهران',
    city: 'تهران',
    district: 'سعادت‌آباد',
    addressLine: 'بلوار دریا، پلاک ۵'
  }
];

async function pickToday(label: string) {
  // The required labels carry an asterisk, so match the label prefix.
  const [input] = await screen.findAllByLabelText(new RegExp(`^${label}`));
  fireEvent.click(input);
  const jalali = dateKeyToJalali(todayDateKey())!;
  fireEvent.click(
    await screen.findByLabelText(formatJalaliDate(jalali.jy, jalali.jm, jalali.jd, { withWeekday: true }))
  );
}

describe('DoctorDashboardPage', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(appointmentService, 'getDoctorOwnAppointments').mockResolvedValue(appointmentsPage);
    vi.spyOn(appointmentService, 'getDoctorOwnSlots').mockResolvedValue(slotsPage());
    vi.spyOn(appointmentService, 'getDoctorAddresses').mockResolvedValue(savedAddresses);
  });

  afterEach(() => {
    cleanup();
  });

  it('opens appointment details from a doctor appointment row', async () => {
    const onNavigate = vi.fn();
    render(<DoctorDashboardPage onNavigate={onNavigate} />);

    expect(await screen.findByText('سارا محمدی')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'جزئیات' }));

    expect(onNavigate).toHaveBeenCalledWith('appointment-detail', { id: 501 });
  });

  it('does not render a detail action without a navigation handler', async () => {
    render(<DoctorDashboardPage />);

    expect(await screen.findByText('سارا محمدی')).toBeDefined();
    expect(screen.queryByRole('button', { name: 'جزئیات' })).toBeNull();
  });

  it('sends addressId when the doctor saves an in-person slot with a saved address', async () => {
    const createSpy = vi
      .spyOn(appointmentService, 'createDoctorSlot')
      .mockResolvedValue(inPersonSlot);
    render(<DoctorDashboardPage />);

    expect(await screen.findByText('سارا محمدی')).toBeDefined();
    fireEvent.click(screen.getAllByRole('button', { name: 'افزودن ساعت حضور' })[0]);

    await pickToday('زمان شروع');
    await pickToday('زمان پایان');

    // End time must be after start time; the default hour is 09. Change it to 10.
    fireEvent.mouseDown(screen.getAllByRole('combobox')[2]);
    fireEvent.click(await screen.findByRole('option', { name: '۱۰' }));

    fireEvent.mouseDown(screen.getAllByRole('combobox')[4]);
    fireEvent.click(await screen.findByRole('option', { name: 'حضوری' }));

    fireEvent.mouseDown(await screen.findByRole('combobox', { name: 'آدرس مطب' }));
    fireEvent.click(await screen.findByRole('option', { name: /مطب دوم/ }));
    fireEvent.click(screen.getByRole('button', { name: 'ثبت ساعت' }));

    await waitFor(() => {
      expect(createSpy).toHaveBeenCalledWith(
        expect.objectContaining({
          sessionType: 'IN_PERSON',
          addressId: 8
        })
      );
    });
    const payload = createSpy.mock.calls[0][0];
    expect(payload).not.toHaveProperty('locationAddress');
  });

  it('shows the empty address message and opens address management when the doctor has no addresses', async () => {
    vi.spyOn(appointmentService, 'getDoctorAddresses').mockResolvedValue([]);
    render(<DoctorDashboardPage />);

    expect(await screen.findByText('سارا محمدی')).toBeDefined();
    fireEvent.click(screen.getAllByRole('button', { name: 'افزودن ساعت حضور' })[0]);

    fireEvent.mouseDown(screen.getAllByRole('combobox')[4]);
    fireEvent.click(await screen.findByRole('option', { name: 'حضوری' }));

    expect(await screen.findByText(/هنوز آدرسی ثبت نشده است/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'مدیریت آدرس‌ها' }));

    expect(await screen.findByRole('button', { name: 'افزودن آدرس' })).toBeDefined();
  });

  it('shows a visible address error when submitting an in-person slot with no saved addresses', async () => {
    vi.spyOn(appointmentService, 'getDoctorAddresses').mockResolvedValue([]);
    render(<DoctorDashboardPage />);

    expect(await screen.findByText('سارا محمدی')).toBeDefined();
    fireEvent.click(screen.getAllByRole('button', { name: 'افزودن ساعت حضور' })[0]);

    fireEvent.mouseDown(screen.getAllByRole('combobox')[4]);
    fireEvent.click(await screen.findByRole('option', { name: 'حضوری' }));

    expect(await screen.findByText(/هنوز آدرسی ثبت نشده است/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'ثبت ساعت' }));

    expect(
      await screen.findByText('برای ویزیت حضوری، انتخاب آدرس مطب الزامی است.')
    ).toBeDefined();
  });

  it('sends neither addressId nor locationAddress for a virtual slot', async () => {
    const createSpy = vi
      .spyOn(appointmentService, 'createDoctorSlot')
      .mockResolvedValue({ ...inPersonSlot, sessionType: 'VIRTUAL', locationAddress: null });
    render(<DoctorDashboardPage />);

    expect(await screen.findByText('سارا محمدی')).toBeDefined();
    fireEvent.click(screen.getAllByRole('button', { name: 'افزودن ساعت حضور' })[0]);

    await pickToday('زمان شروع');
    await pickToday('زمان پایان');

    fireEvent.mouseDown(screen.getAllByRole('combobox')[2]);
    fireEvent.click(await screen.findByRole('option', { name: '۱۰' }));

    fireEvent.click(screen.getByRole('button', { name: 'ثبت ساعت' }));

    await waitFor(() => {
      expect(createSpy).toHaveBeenCalledWith(
        expect.objectContaining({ sessionType: 'VIRTUAL' })
      );
    });
    const payload = createSpy.mock.calls[0][0];
    expect(payload).not.toHaveProperty('addressId');
    expect(payload).not.toHaveProperty('locationAddress');
  });

  it('renders the saved slot and its address from the page content', async () => {
    vi.spyOn(appointmentService, 'getDoctorOwnSlots').mockResolvedValue(slotsPage([inPersonSlot]));
    render(<DoctorDashboardPage />);

    expect(await screen.findByText(/تهران، ولیعصر، پلاک ۱۰/)).toBeDefined();
  });

  it('requests the next page of the doctor slots', async () => {
    const slotsSpy = vi
      .spyOn(appointmentService, 'getDoctorOwnSlots')
      .mockResolvedValue(slotsPage([inPersonSlot], 3));
    render(<DoctorDashboardPage />);

    expect(
      await screen.findByRole('navigation', { name: 'صفحه‌بندی ساعات حضور پزشک' })
    ).toBeDefined();
    expect(slotsSpy).toHaveBeenCalledWith(false, { page: 0, size: 20 });

    fireEvent.click(screen.getByRole('button', { name: /صفحه بعد/ }));

    await waitFor(() => {
      expect(slotsSpy).toHaveBeenCalledWith(false, { page: 1, size: 20 });
    });
  });
});
