import React, { useCallback, useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Checkbox,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  FormControlLabel,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import {
  appointmentService,
  type SavedAddress,
  type SavedAddressRequest
} from '../../services/appointmentService';
import { locationService, type DistrictItem, type LocationItem } from '../../services/locationService';
import { extractErrorMessage, extractFieldErrors } from '../../utils/errorUtils';
import { normalizeDigits } from '../../utils/text';
import { formatAddressText, formatAddressOption } from '../../utils/address';

interface DoctorAddressDialogProps {
  open: boolean;
  onClose: () => void;
  onAddressesChanged?: () => void;
}

interface AddressFormState {
  label: string;
  phone: string;
  provinceId: number | '';
  cityId: number | '';
  district: string;
  addressLine: string;
  postalCode: string;
  lat: string;
  lng: string;
  isPrimary: boolean;
}

const EMPTY_FORM: AddressFormState = {
  label: '',
  phone: '',
  provinceId: '',
  cityId: '',
  district: '',
  addressLine: '',
  postalCode: '',
  lat: '',
  lng: '',
  isPrimary: false
};

const isConflictError = (err: unknown): boolean => {
  if (!err || typeof err !== 'object') return false;
  const record = err as { status?: unknown; code?: unknown };
  return record.status === 409 || record.code === 'BIZ-004';
};

export default function DoctorAddressDialog({
  open,
  onClose,
  onAddressesChanged
}: DoctorAddressDialogProps) {
  const [mode, setMode] = useState<'list' | 'create' | 'edit'>('list');
  const [editingId, setEditingId] = useState<number | null>(null);
  const [addresses, setAddresses] = useState<SavedAddress[]>([]);
  const [listLoading, setListLoading] = useState(false);
  const [listError, setListError] = useState('');
  const [formError, setFormError] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);
  const [deletingId, setDeletingId] = useState<number | null>(null);

  const [form, setForm] = useState<AddressFormState>(EMPTY_FORM);
  const [provinces, setProvinces] = useState<LocationItem[]>([]);
  const [cities, setCities] = useState<LocationItem[]>([]);
  const [districts, setDistricts] = useState<DistrictItem[]>([]);

  const loadAddresses = useCallback(async () => {
    setListLoading(true);
    setListError('');
    try {
      const data = await appointmentService.getDoctorAddresses();
      setAddresses(Array.isArray(data) ? data : []);
    } catch (err: unknown) {
      setListError(extractErrorMessage(err, 'خطا در دریافت آدرس‌ها.'));
    } finally {
      setListLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!open) return;
    setMode('list');
    setEditingId(null);
    setFormError('');
    setFieldErrors({});
    setListError('');
    void loadAddresses();
  }, [open, loadAddresses]);

  const openCreateForm = async () => {
    setMode('create');
    setEditingId(null);
    setForm(EMPTY_FORM);
    setCities([]);
    setDistricts([]);
    setFormError('');
    setFieldErrors({});
    try {
      const data = await locationService.listProvinces();
      setProvinces(Array.isArray(data) ? data : []);
    } catch (err: unknown) {
      setProvinces([]);
      setFormError(extractErrorMessage(err, 'خطا در دریافت استان‌ها.'));
    }
  };

  const openEditForm = async (address: SavedAddress) => {
    setMode('edit');
    setEditingId(address.id ?? null);
    setForm({
      label: address.label ?? '',
      phone: address.phone ?? '',
      provinceId: '',
      cityId: '',
      district: address.district ?? '',
      addressLine: address.addressLine ?? '',
      postalCode: address.postalCode ?? '',
      lat: address.lat != null ? String(address.lat) : '',
      lng: address.lng != null ? String(address.lng) : '',
      isPrimary: Boolean(address.isPrimary)
    });
    setCities([]);
    setDistricts([]);
    setFormError('');
    setFieldErrors({});
    try {
      const provinceList = await locationService.listProvinces();
      setProvinces(Array.isArray(provinceList) ? provinceList : []);
      let province = provinceList.find((item) => item.name === address.province);
      let cityList: LocationItem[] = [];
      if (province) {
        cityList = await locationService.listCities(province.id);
      } else if (address.cityId != null) {
        for (const candidate of provinceList) {
          const candidateCities = await locationService.listCities(candidate.id);
          if (candidateCities.some((city) => city.id === address.cityId)) {
            province = candidate;
            cityList = candidateCities;
            break;
          }
        }
      }
      setProvinceIdOnForm(province?.id ?? '');
      setCities(cityList);
      const city =
        cityList.find((item) => item.id === address.cityId) ??
        cityList.find((item) => item.name === address.city);
      if (city) {
        setForm((previous) => ({ ...previous, cityId: city.id }));
        const districtList = await locationService.listDistricts(city.id);
        setDistricts(Array.isArray(districtList) ? districtList : []);
      }
    } catch (err: unknown) {
      setFormError(extractErrorMessage(err, 'خطا در دریافت اطلاعات مکانی.'));
    }
  };

  const setProvinceIdOnForm = (provinceId: number | '') => {
    setForm((previous) => ({ ...previous, provinceId }));
  };

  const handleProvinceChange = async (rawValue: string) => {
    const provinceId = rawValue === '' ? '' : Number(rawValue);
    setForm((previous) => ({
      ...previous,
      provinceId,
      cityId: '',
      district: ''
    }));
    setCities([]);
    setDistricts([]);
    setFieldErrors((previous) => ({ ...previous, cityId: '' }));
    if (provinceId === '') return;
    try {
      const data = await locationService.listCities(provinceId);
      setCities(Array.isArray(data) ? data : []);
    } catch (err: unknown) {
      setCities([]);
      setFormError(extractErrorMessage(err, 'خطا در دریافت شهرها.'));
    }
  };

  const handleCityChange = async (rawValue: string) => {
    const cityId = rawValue === '' ? '' : Number(rawValue);
    setForm((previous) => ({ ...previous, cityId, district: '' }));
    setDistricts([]);
    setFieldErrors((previous) => ({ ...previous, cityId: '' }));
    if (cityId === '') return;
    try {
      const data = await locationService.listDistricts(cityId);
      setDistricts(Array.isArray(data) ? data : []);
    } catch {
      setDistricts([]);
    }
  };

  const handleDelete = async (address: SavedAddress) => {
    if (address.id == null) return;
    setDeletingId(address.id);
    setListError('');
    try {
      await appointmentService.deleteDoctorAddress(address.id);
      await loadAddresses();
      onAddressesChanged?.();
    } catch (err: unknown) {
      if (isConflictError(err)) {
        setListError('این آدرس در ساعات حضور استفاده شده و قابل حذف نیست');
      } else {
        setListError(extractErrorMessage(err, 'خطا در حذف آدرس.'));
      }
    } finally {
      setDeletingId(null);
    }
  };

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault();
    if (saving) return;

    setFormError('');
    const nextFieldErrors: Record<string, string> = {};
    if (form.cityId === '') {
      nextFieldErrors.cityId = 'شهر را انتخاب کنید.';
    }
    if (Object.keys(nextFieldErrors).length > 0) {
      setFieldErrors(nextFieldErrors);
      setFormError('لطفاً خطاهای فرم را برطرف کنید.');
      return;
    }

    const latRaw = normalizeDigits(form.lat).trim();
    const lngRaw = normalizeDigits(form.lng).trim();
    if ((latRaw && !lngRaw) || (!latRaw && lngRaw)) {
      setFormError('عرض و طول جغرافیایی باید با هم وارد شوند.');
      return;
    }
    let lat: number | undefined;
    let lng: number | undefined;
    if (latRaw) {
      const parsedLat = Number(latRaw);
      const parsedLng = Number(lngRaw);
      if (!Number.isFinite(parsedLat) || !Number.isFinite(parsedLng)) {
        setFormError('مقدار مختصات جغرافیایی معتبر نیست.');
        return;
      }
      lat = parsedLat;
      lng = parsedLng;
    }

    const payload: SavedAddressRequest = {
      label: form.label.trim() || undefined,
      phone: normalizeDigits(form.phone).trim() || undefined,
      cityId: Number(form.cityId),
      district: form.district || undefined,
      addressLine: form.addressLine.trim() || undefined,
      postalCode: normalizeDigits(form.postalCode).trim() || undefined,
      lat,
      lng,
      isPrimary: form.isPrimary
    };

    setSaving(true);
    setFieldErrors({});
    try {
      if (mode === 'edit' && editingId != null) {
        await appointmentService.updateDoctorAddress(editingId, payload);
      } else {
        await appointmentService.createDoctorAddress(payload);
      }
      await loadAddresses();
      onAddressesChanged?.();
      setMode('list');
      setEditingId(null);
    } catch (err: unknown) {
      setFormError(extractErrorMessage(err, 'خطا در ذخیره آدرس.'));
      setFieldErrors(extractFieldErrors(err));
    } finally {
      setSaving(false);
    }
  };

  const districtNames = districts.map((district) => district.name);
  if (form.district && !districtNames.includes(form.district)) {
    districtNames.unshift(form.district);
  }

  return (
    <Dialog open={open} onClose={() => !saving && onClose()} maxWidth="md" fullWidth>
      <DialogTitle>مدیریت آدرس‌ها</DialogTitle>
      <DialogContent dividers>
        {mode === 'list' ? (
          <Stack spacing={2}>
            {listError && (
              <Alert severity="error" role="alert">
                {listError}
              </Alert>
            )}
            <Box>
              <Button variant="contained" onClick={() => void openCreateForm()} disabled={listLoading}>
                افزودن آدرس
              </Button>
            </Box>
            {listLoading ? (
              <Typography variant="body2" color="text.secondary">
                در حال بارگذاری آدرس‌ها...
              </Typography>
            ) : addresses.length === 0 ? (
              <Typography variant="body2" color="text.secondary">
                هنوز آدرسی ثبت نشده است.
              </Typography>
            ) : (
              <Stack spacing={1.5}>
                {addresses.map((address, index) => (
                  <Box
                    key={address.id ?? index}
                    sx={{
                      p: 1.5,
                      borderRadius: 2,
                      border: '1px solid',
                      borderColor: 'divider'
                    }}
                  >
                    <Stack
                      direction={{ xs: 'column', sm: 'row' }}
                      spacing={1}
                      sx={{ justifyContent: 'space-between', alignItems: { sm: 'center' } }}
                    >
                      <Box sx={{ minWidth: 0 }}>
                        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                          <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                            {address.label?.trim() || 'آدرس مطب'}
                          </Typography>
                          {address.isPrimary && (
                            <Chip size="small" color="primary" label="پیش‌فرض" />
                          )}
                        </Stack>
                        <Typography variant="body2" color="text.secondary">
                          {formatAddressText(address) || 'نشانی ثبت نشده است.'}
                        </Typography>
                        {address.phone && (
                          <Typography variant="caption" color="text.secondary">
                            تلفن: {address.phone}
                          </Typography>
                        )}
                      </Box>
                      <Stack direction="row" spacing={1}>
                        <Button
                          size="small"
                          variant="outlined"
                          onClick={() => void openEditForm(address)}
                        >
                          ویرایش
                        </Button>
                        <Button
                          size="small"
                          variant="outlined"
                          color="error"
                          disabled={deletingId === address.id}
                          onClick={() => void handleDelete(address)}
                        >
                          حذف
                        </Button>
                      </Stack>
                    </Stack>
                  </Box>
                ))}
              </Stack>
            )}
          </Stack>
        ) : (
          <Box component="form" onSubmit={handleSubmit} noValidate>
            <Stack spacing={2}>
              {formError && (
                <Alert severity="error" role="alert">
                  {formError}
                </Alert>
              )}
              <TextField
                label="عنوان آدرس"
                value={form.label}
                onChange={(e) => setForm((p) => ({ ...p, label: e.target.value }))}
                disabled={saving}
                size="small"
                fullWidth
                error={Boolean(fieldErrors.label)}
                helperText={fieldErrors.label}
              />
              <TextField
                label="شماره تماس"
                value={form.phone}
                onChange={(e) => setForm((p) => ({ ...p, phone: e.target.value }))}
                disabled={saving}
                size="small"
                fullWidth
                slotProps={{ htmlInput: { dir: 'ltr' } }}
                error={Boolean(fieldErrors.phone)}
                helperText={fieldErrors.phone}
              />
              <FormControl fullWidth size="small">
                <InputLabel id="address-province-label">استان</InputLabel>
                <Select
                  labelId="address-province-label"
                  id="address-province"
                  label="استان"
                  value={form.provinceId === '' ? '' : String(form.provinceId)}
                  onChange={(e) => void handleProvinceChange(String(e.target.value))}
                  disabled={saving}
                >
                  <MenuItem value="">انتخاب استان</MenuItem>
                  {provinces.map((province) => (
                    <MenuItem key={province.id} value={String(province.id)}>
                      {province.name}
                    </MenuItem>
                  ))}
                </Select>
              </FormControl>
              <FormControl fullWidth size="small" error={Boolean(fieldErrors.cityId)}>
                <InputLabel id="address-city-label">شهر</InputLabel>
                <Select
                  labelId="address-city-label"
                  id="address-city"
                  label="شهر"
                  value={form.cityId === '' ? '' : String(form.cityId)}
                  onChange={(e) => void handleCityChange(String(e.target.value))}
                  // In edit mode a legacy address may have no matching province yet; keep the
                  // city select enabled so the doctor can see the placeholder and pick a city
                  // after choosing a province. Create mode still waits for a province.
                  disabled={saving || (mode === 'create' && form.provinceId === '')}
                >
                  <MenuItem value="">انتخاب شهر</MenuItem>
                  {cities.map((city) => (
                    <MenuItem key={city.id} value={String(city.id)}>
                      {city.name}
                    </MenuItem>
                  ))}
                </Select>
                {fieldErrors.cityId && (
                  <Typography variant="caption" color="error">
                    {fieldErrors.cityId}
                  </Typography>
                )}
              </FormControl>
              <FormControl fullWidth size="small">
                <InputLabel id="address-district-label">محله</InputLabel>
                <Select
                  labelId="address-district-label"
                  id="address-district"
                  label="محله"
                  value={form.district}
                  onChange={(e) => setForm((p) => ({ ...p, district: String(e.target.value) }))}
                  disabled={saving || form.cityId === ''}
                >
                  <MenuItem value="">بدون محله</MenuItem>
                  {districtNames.map((name) => (
                    <MenuItem key={name} value={name}>
                      {name}
                    </MenuItem>
                  ))}
                </Select>
              </FormControl>
              <TextField
                label="نشانی دقیق"
                value={form.addressLine}
                onChange={(e) => setForm((p) => ({ ...p, addressLine: e.target.value }))}
                disabled={saving}
                size="small"
                fullWidth
                error={Boolean(fieldErrors.addressLine)}
                helperText={fieldErrors.addressLine}
              />
              <TextField
                label="کد پستی"
                value={form.postalCode}
                onChange={(e) => setForm((p) => ({ ...p, postalCode: e.target.value }))}
                disabled={saving}
                size="small"
                fullWidth
                slotProps={{ htmlInput: { dir: 'ltr', inputMode: 'numeric' } }}
                error={Boolean(fieldErrors.postalCode)}
                helperText={fieldErrors.postalCode}
              />
              <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
                <TextField
                  label="عرض جغرافیایی (lat)"
                  value={form.lat}
                  onChange={(e) => setForm((p) => ({ ...p, lat: e.target.value }))}
                  disabled={saving}
                  size="small"
                  fullWidth
                  slotProps={{ htmlInput: { dir: 'ltr', inputMode: 'decimal' } }}
                  error={Boolean(fieldErrors.lat)}
                  helperText={fieldErrors.lat}
                />
                <TextField
                  label="طول جغرافیایی (lng)"
                  value={form.lng}
                  onChange={(e) => setForm((p) => ({ ...p, lng: e.target.value }))}
                  disabled={saving}
                  size="small"
                  fullWidth
                  slotProps={{ htmlInput: { dir: 'ltr', inputMode: 'decimal' } }}
                  error={Boolean(fieldErrors.lng)}
                  helperText={fieldErrors.lng}
                />
              </Stack>
              <FormControlLabel
                control={
                  <Checkbox
                    checked={form.isPrimary}
                    onChange={(e) => setForm((p) => ({ ...p, isPrimary: e.target.checked }))}
                    disabled={saving}
                  />
                }
                label="آدرس پیش‌فرض"
              />
              <Stack direction="row" spacing={1} sx={{ justifyContent: 'flex-end' }}>
                <Button
                  variant="text"
                  onClick={() => {
                    setMode('list');
                    setEditingId(null);
                    setFormError('');
                    setFieldErrors({});
                  }}
                  disabled={saving}
                >
                  انصراف
                </Button>
                <Button type="submit" variant="contained" disabled={saving}>
                  {saving ? 'در حال ذخیره...' : 'ذخیره آدرس'}
                </Button>
              </Stack>
            </Stack>
          </Box>
        )}
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button onClick={onClose} disabled={saving}>
          بستن
        </Button>
      </DialogActions>
    </Dialog>
  );
}
