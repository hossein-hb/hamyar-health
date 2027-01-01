import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import DoctorAddressDialog from './DoctorAddressDialog';
import { appointmentService, type SavedAddress } from '../../services/appointmentService';
import { locationService } from '../../services/locationService';

const addresses: SavedAddress[] = [
  {
    id: 7,
    label: 'مطب اصلی',
    phone: '02188888888',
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

describe('DoctorAddressDialog', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(appointmentService, 'getDoctorAddresses').mockResolvedValue(addresses);
    vi.spyOn(locationService, 'listProvinces').mockResolvedValue([{ id: 1, name: 'تهران' }]);
    vi.spyOn(locationService, 'listCities').mockResolvedValue([
      { id: 12, name: 'تهران', provinceId: 1 }
    ]);
    vi.spyOn(locationService, 'listDistricts').mockResolvedValue([{ name: 'ونک' }]);
  });

  afterEach(() => {
    cleanup();
  });

  it('renders saved addresses with the primary badge', async () => {
    render(<DoctorAddressDialog open onClose={vi.fn()} />);

    expect(await screen.findByText('مطب اصلی')).toBeDefined();
    expect(screen.getByText('مطب دوم')).toBeDefined();
    expect(screen.getByText('پیش‌فرض')).toBeDefined();
    expect(screen.getByText(/خیابان ولیعصر، پلاک ۱۰/)).toBeDefined();
  });

  it('loads cities after province selection and districts after city selection, then sends the cityId and primary flag', async () => {
    const createSpy = vi
      .spyOn(appointmentService, 'createDoctorAddress')
      .mockResolvedValue(addresses[0]);
    render(<DoctorAddressDialog open onClose={vi.fn()} />);

    await screen.findByText('مطب اصلی');
    fireEvent.click(screen.getByRole('button', { name: 'افزودن آدرس' }));

    fireEvent.mouseDown(await screen.findByRole('combobox', { name: 'استان' }));
    fireEvent.click(await screen.findByRole('option', { name: 'تهران' }));

    await waitFor(() => {
      expect(locationService.listCities).toHaveBeenCalledWith(1);
    });
    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'شهر' }));
    fireEvent.click(await screen.findByRole('option', { name: 'تهران' }));

    await waitFor(() => {
      expect(locationService.listDistricts).toHaveBeenCalledWith(12);
    });
    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'محله' }));
    fireEvent.click(await screen.findByRole('option', { name: 'ونک' }));

    fireEvent.change(screen.getByLabelText('عنوان آدرس'), { target: { value: 'مطب جدید' } });
    fireEvent.change(screen.getByLabelText('شماره تماس'), { target: { value: '02177777777' } });
    fireEvent.change(screen.getByLabelText('نشانی دقیق'), {
      target: { value: 'خیابان شریعتی، پلاک ۲۰' }
    });
    fireEvent.change(screen.getByLabelText('کد پستی'), { target: { value: '1234567890' } });
    fireEvent.change(screen.getByLabelText('عرض جغرافیایی (lat)'), { target: { value: '35.7' } });
    fireEvent.change(screen.getByLabelText('طول جغرافیایی (lng)'), { target: { value: '51.4' } });
    fireEvent.click(screen.getByLabelText('آدرس پیش‌فرض'));
    fireEvent.click(screen.getByRole('button', { name: 'ذخیره آدرس' }));

    await waitFor(() => {
      expect(createSpy).toHaveBeenCalledWith({
        label: 'مطب جدید',
        phone: '02177777777',
        cityId: 12,
        district: 'ونک',
        addressLine: 'خیابان شریعتی، پلاک ۲۰',
        postalCode: '1234567890',
        lat: 35.7,
        lng: 51.4,
        isPrimary: true
      });
    });
  });

  it('requires a city and rejects a lone coordinate before submitting', async () => {
    const createSpy = vi.spyOn(appointmentService, 'createDoctorAddress');
    render(<DoctorAddressDialog open onClose={vi.fn()} />);

    await screen.findByText('مطب اصلی');
    fireEvent.click(screen.getByRole('button', { name: 'افزودن آدرس' }));
    await screen.findByRole('combobox', { name: 'استان' });

    fireEvent.click(screen.getByRole('button', { name: 'ذخیره آدرس' }));
    expect(await screen.findByText('شهر را انتخاب کنید.')).toBeDefined();
    expect(createSpy).not.toHaveBeenCalled();

    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'استان' }));
    fireEvent.click(await screen.findByRole('option', { name: 'تهران' }));
    await waitFor(() => {
      expect(locationService.listCities).toHaveBeenCalled();
    });
    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'شهر' }));
    fireEvent.click(await screen.findByRole('option', { name: 'تهران' }));

    fireEvent.change(screen.getByLabelText('عرض جغرافیایی (lat)'), { target: { value: '35.7' } });
    fireEvent.click(screen.getByRole('button', { name: 'ذخیره آدرس' }));

    expect(await screen.findByText('عرض و طول جغرافیایی باید با هم وارد شوند.')).toBeDefined();
    expect(createSpy).not.toHaveBeenCalled();
  });

  it('submits PUT when editing an address', async () => {
    const updateSpy = vi
      .spyOn(appointmentService, 'updateDoctorAddress')
      .mockResolvedValue(addresses[1]);
    render(<DoctorAddressDialog open onClose={vi.fn()} />);

    await screen.findByText('مطب دوم');
    const editButtons = screen.getAllByRole('button', { name: 'ویرایش' });
    fireEvent.click(editButtons[1]);

    await waitFor(() => {
      expect(locationService.listDistricts).toHaveBeenCalledWith(12);
    });
    const labelInput = (await screen.findByLabelText('عنوان آدرس')) as HTMLInputElement;
    expect(labelInput.value).toBe('مطب دوم');
    fireEvent.change(labelInput, { target: { value: 'مطب جدید دوم' } });
    fireEvent.click(screen.getByRole('button', { name: 'ذخیره آدرس' }));

    await waitFor(() => {
      expect(updateSpy).toHaveBeenCalledWith(
        8,
        expect.objectContaining({
          label: 'مطب جدید دوم',
          cityId: 12,
          district: 'سعادت‌آباد',
          isPrimary: false
        })
      );
    });
  });

  it('keeps the city select enabled when editing a legacy address with no matching city and allows picking one', async () => {
    const legacyAddress: SavedAddress = {
      id: 9,
      label: 'مطب قدیمی',
      isPrimary: false,
      province: 'استان نامعتبر',
      city: 'شهر نامعتبر',
      addressLine: 'نشانی قدیمی'
    };
    vi.spyOn(appointmentService, 'getDoctorAddresses').mockResolvedValue([
      ...addresses,
      legacyAddress
    ]);
    render(<DoctorAddressDialog open onClose={vi.fn()} />);

    await screen.findByText('مطب قدیمی');
    const editButtons = screen.getAllByRole('button', { name: 'ویرایش' });
    fireEvent.click(editButtons[2]);

    const citySelect = await screen.findByRole('combobox', { name: 'شهر' });
    expect(citySelect.getAttribute('aria-disabled')).not.toBe('true');

    // The enabled empty city select opens its menu and shows the placeholder option.
    fireEvent.mouseDown(citySelect);
    fireEvent.click(await screen.findByRole('option', { name: 'انتخاب شهر' }));

    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'استان' }));
    fireEvent.click(await screen.findByRole('option', { name: 'تهران' }));
    await waitFor(() => {
      expect(locationService.listCities).toHaveBeenCalledWith(1);
    });

    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'شهر' }));
    fireEvent.click(await screen.findByRole('option', { name: 'تهران' }));
    await waitFor(() => {
      expect(locationService.listDistricts).toHaveBeenCalledWith(12);
    });
  });

  it('calls DELETE and keeps the list with a clear message on a 409 BIZ-004 conflict', async () => {
    const deleteSpy = vi
      .spyOn(appointmentService, 'deleteDoctorAddress')
      .mockRejectedValue({ status: 409, code: 'BIZ-004', message: 'conflict' });
    render(<DoctorAddressDialog open onClose={vi.fn()} />);

    await screen.findByText('مطب اصلی');
    fireEvent.click(screen.getAllByRole('button', { name: 'حذف' })[0]);

    await waitFor(() => {
      expect(deleteSpy).toHaveBeenCalledWith(7);
    });
    expect(
      await screen.findByText('این آدرس در ساعات حضور استفاده شده و قابل حذف نیست')
    ).toBeDefined();
    expect(screen.getByText('مطب اصلی')).toBeDefined();
    expect(screen.getByText('مطب دوم')).toBeDefined();
  });
});
