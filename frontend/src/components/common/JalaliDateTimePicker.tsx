import React from 'react';
import { FormControl, InputLabel, MenuItem, Select, Stack } from '@mui/material';
import JalaliDatePicker from './JalaliDatePicker';
import { formatPersianPlainNumber } from '../../utils/text';

export interface JalaliDateTimePickerProps {
  label: string;
  /** Gregorian local value (YYYY-MM-DDTHH:mm) built from a Jalali date and Persian time. */
  value: string;
  onChange: (value: string) => void;
  helperText?: React.ReactNode;
  error?: boolean;
  required?: boolean;
  disabled?: boolean;
}

const HOURS = Array.from({ length: 24 }, (_, index) => String(index).padStart(2, '0'));
const MINUTES = Array.from({ length: 60 }, (_, index) => String(index).padStart(2, '0'));

/** Jalali date picker plus Persian hour and minute selectors. */
export default function JalaliDateTimePicker({
  label,
  value,
  onChange,
  helperText,
  error = false,
  required = false,
  disabled = false
}: JalaliDateTimePickerProps) {
  const datePart = value ? value.slice(0, 10) : '';
  const timePart = value ? value.slice(11, 16) : '';
  const hour = /^\d{2}$/.test(timePart.slice(0, 2)) ? timePart.slice(0, 2) : '09';
  const minute = /^\d{2}$/.test(timePart.slice(3, 5)) ? timePart.slice(3, 5) : '00';

  const emit = (nextDate: string, nextHour: string, nextMinute: string) => {
    if (!nextDate) {
      onChange('');
      return;
    }
    onChange(`${nextDate}T${nextHour}:${nextMinute}`);
  };

  const hourLabelId = `${label}-hour-label`;
  const minuteLabelId = `${label}-minute-label`;

  return (
    <Stack spacing={1.5}>
      <JalaliDatePicker
        label={label}
        value={datePart}
        onChange={(nextDate) => emit(nextDate, hour, minute)}
        helperText={helperText}
        error={error}
        required={required}
        disabled={disabled}
      />
      <Stack direction="row" spacing={1.5}>
        <FormControl fullWidth size="small" disabled={disabled}>
          <InputLabel id={hourLabelId}>ساعت</InputLabel>
          <Select
            labelId={hourLabelId}
            label="ساعت"
            value={hour}
            onChange={(event) => emit(datePart, String(event.target.value), minute)}
            slotProps={{ input: { 'aria-label': `${label} - ساعت` } }}
          >
            {HOURS.map((item) => (
              <MenuItem key={item} value={item}>
                {formatPersianPlainNumber(Number(item))}
              </MenuItem>
            ))}
          </Select>
        </FormControl>
        <FormControl fullWidth size="small" disabled={disabled}>
          <InputLabel id={minuteLabelId}>دقیقه</InputLabel>
          <Select
            labelId={minuteLabelId}
            label="دقیقه"
            value={minute}
            onChange={(event) => emit(datePart, hour, String(event.target.value))}
            slotProps={{ input: { 'aria-label': `${label} - دقیقه` } }}
          >
            {MINUTES.map((item) => (
              <MenuItem key={item} value={item}>
                {formatPersianPlainNumber(Number(item))}
              </MenuItem>
            ))}
          </Select>
        </FormControl>
      </Stack>
    </Stack>
  );
}
