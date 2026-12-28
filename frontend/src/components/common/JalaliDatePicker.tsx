import React, { useMemo, useState } from 'react';
import {
  Box,
  ButtonBase,
  IconButton,
  InputAdornment,
  Popover,
  Stack,
  TextField,
  Typography
} from '@mui/material';
import {
  CalendarMonth as CalendarIcon,
  ChevronLeft,
  ChevronRight,
  KeyboardDoubleArrowLeft,
  KeyboardDoubleArrowRight
} from '@mui/icons-material';
import {
  JALALI_MONTH_NAMES,
  JALALI_WEEKDAY_NAMES,
  JALALI_WEEKDAY_SHORT_NAMES,
  formatJalaliDate,
  formatJalaliDateKey,
  jalaliMonthLength,
  jalaliToDateKey,
  jalaliWeekdayIndex,
  todayDateKey,
  dateKeyToJalali
} from '../../utils/jalali';
import { formatPersianPlainNumber } from '../../utils/text';

export interface JalaliDatePickerProps {
  label: string;
  /** Gregorian calendar day key (YYYY-MM-DD); the user always sees and picks Jalali dates. */
  value: string;
  onChange: (value: string) => void;
  helperText?: React.ReactNode;
  error?: boolean;
  required?: boolean;
  disabled?: boolean;
  size?: 'small' | 'medium';
  minDateKey?: string;
  maxDateKey?: string;
  id?: string;
  'data-testid'?: string;
}

/**
 * Jalali (Persian) date picker. The stored value stays a Gregorian day key; the calendar,
 * month/year navigation and labels are fully Jalali and RTL.
 */
export default function JalaliDatePicker({
  label,
  value,
  onChange,
  helperText,
  error = false,
  required = false,
  disabled = false,
  size = 'small',
  minDateKey,
  maxDateKey,
  id,
  'data-testid': testId
}: JalaliDatePickerProps) {
  const [anchorEl, setAnchorEl] = useState<HTMLElement | null>(null);
  const todayKey = todayDateKey();
  const todayJalali = dateKeyToJalali(todayKey) ?? { jy: 1404, jm: 1, jd: 1 };
  const selected = value ? dateKeyToJalali(value) : null;

  const [viewYear, setViewYear] = useState<number>(selected?.jy ?? todayJalali.jy);
  const [viewMonth, setViewMonth] = useState<number>(selected?.jm ?? todayJalali.jm);

  const open = Boolean(anchorEl);

  const openCalendar = (event: React.MouseEvent<HTMLElement> | React.KeyboardEvent<HTMLElement>) => {
    if (disabled) return;
    const current = value ? dateKeyToJalali(value) : null;
    setViewYear(current?.jy ?? todayJalali.jy);
    setViewMonth(current?.jm ?? todayJalali.jm);
    setAnchorEl(event.currentTarget as HTMLElement);
  };

  const closeCalendar = () => setAnchorEl(null);

  const moveYear = (delta: number) => setViewYear((year) => year + delta);

  const moveMonth = (delta: number) => {
    setViewMonth((month) => {
      const next = month + delta;
      if (next < 1) {
        setViewYear((year) => year - 1);
        return 12;
      }
      if (next > 12) {
        setViewYear((year) => year + 1);
        return 1;
      }
      return next;
    });
  };

  const daysInMonth = jalaliMonthLength(viewYear, viewMonth);
  const firstWeekday = jalaliWeekdayIndex(viewYear, viewMonth, 1);

  const cells = useMemo(() => {
    const result: Array<{ day: number; key: string } | null> = [];
    for (let i = 0; i < firstWeekday; i += 1) result.push(null);
    for (let day = 1; day <= daysInMonth; day += 1) {
      result.push({ day, key: jalaliToDateKey(viewYear, viewMonth, day) });
    }
    while (result.length % 7 !== 0) result.push(null);
    return result;
  }, [firstWeekday, daysInMonth, viewYear, viewMonth]);

  const isOutOfRange = (key: string): boolean => {
    if (minDateKey && key < minDateKey) return true;
    if (maxDateKey && key > maxDateKey) return true;
    return false;
  };

  const handleSelectDay = (key: string) => {
    if (!key) return;
    onChange(key);
    closeCalendar();
  };

  return (
    <>
      <TextField
        id={id}
        label={label}
        value={value ? formatJalaliDateKey(value) : ''}
        placeholder="انتخاب تاریخ"
        onClick={openCalendar}
        onKeyDown={(event) => {
          if (event.key === 'Enter' || event.key === ' ' || event.key === 'ArrowDown') {
            event.preventDefault();
            openCalendar(event);
          }
        }}
        required={required}
        disabled={disabled}
        error={error}
        helperText={helperText}
        size={size}
        fullWidth
        sx={{ direction: 'rtl' }}
        slotProps={{
          htmlInput: { readOnly: true, 'data-date-key': value || '' },
          input: {
            endAdornment: (
              <InputAdornment position="end">
                <CalendarIcon fontSize="small" color={disabled ? 'disabled' : 'action'} />
              </InputAdornment>
            )
          }
        }}
      />

      <Popover
        open={open}
        anchorEl={anchorEl}
        onClose={closeCalendar}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}
        transformOrigin={{ vertical: 'top', horizontal: 'right' }}
        marginThreshold={8}
        slotProps={{
          paper: {
            dir: 'rtl',
            sx: {
              p: 1.5,
              mt: 0.5,
              borderRadius: 3,
              width: { xs: 'calc(100vw - 24px)', sm: 320 },
              maxWidth: 'calc(100vw - 24px)',
              direction: 'rtl',
              textAlign: 'start'
            }
          }
        }}
      >
        <Box dir="rtl" data-testid={testId ? `${testId}-calendar` : 'jalali-calendar'}>
          <Stack direction="row" sx={{ alignItems: 'center', justifyContent: 'space-between', mb: 1 }}>
            <IconButton size="small" aria-label="سال قبل" onClick={() => moveYear(-1)}>
              <KeyboardDoubleArrowRight fontSize="small" />
            </IconButton>
            <IconButton size="small" aria-label="ماه قبل" onClick={() => moveMonth(-1)}>
              <ChevronRight fontSize="small" />
            </IconButton>
            <Typography variant="subtitle2" sx={{ fontWeight: 700 }} aria-live="polite">
              {JALALI_MONTH_NAMES[viewMonth - 1]} {formatPersianPlainNumber(viewYear)}
            </Typography>
            <IconButton size="small" aria-label="ماه بعد" onClick={() => moveMonth(1)}>
              <ChevronLeft fontSize="small" />
            </IconButton>
            <IconButton size="small" aria-label="سال بعد" onClick={() => moveYear(1)}>
              <KeyboardDoubleArrowLeft fontSize="small" />
            </IconButton>
          </Stack>

          <Box
            sx={{
              display: 'grid',
              gridTemplateColumns: 'repeat(7, 1fr)',
              gap: 0.25,
              mb: 0.5
            }}
          >
            {JALALI_WEEKDAY_SHORT_NAMES.map((shortName, index) => (
              <Box
                key={shortName}
                aria-label={JALALI_WEEKDAY_NAMES[index]}
                sx={{
                  textAlign: 'center',
                  py: 0.5,
                  color: 'text.secondary',
                  fontSize: '0.78rem',
                  fontWeight: 700
                }}
              >
                {shortName}
              </Box>
            ))}
          </Box>

          <Box sx={{ display: 'grid', gridTemplateColumns: 'repeat(7, 1fr)', gap: 0.25 }}>
            {cells.map((cell, index) => {
              if (!cell) return <Box key={`blank-${index}`} />;
              const isSelected = cell.key === value;
              const isToday = cell.key === todayKey;
              const cellDisabled = isOutOfRange(cell.key);
              return (
                <ButtonBase
                  key={cell.key}
                  onClick={() => handleSelectDay(cell.key)}
                  disabled={cellDisabled}
                  aria-label={formatJalaliDate(viewYear, viewMonth, cell.day, { withWeekday: true })}
                  aria-pressed={isSelected}
                  sx={{
                    width: 38,
                    height: 38,
                    mx: 'auto',
                    borderRadius: 2,
                    fontSize: '0.9rem',
                    fontWeight: isSelected ? 800 : 500,
                    color: cellDisabled ? 'text.disabled' : 'text.primary',
                    bgcolor: isSelected ? 'primary.main' : 'transparent',
                    border: isToday && !isSelected ? '1.5px solid' : '1.5px solid transparent',
                    borderColor: isToday && !isSelected ? 'primary.main' : 'transparent',
                    transition: 'background-color .15s ease, color .15s ease, transform .15s ease',
                    '&:hover': {
                      bgcolor: isSelected ? 'primary.dark' : 'action.hover',
                      transform: cellDisabled ? 'none' : 'translateY(-1px)'
                    },
                    '&.Mui-selected, &.Mui-focused': { bgcolor: 'primary.main' },
                    '&.Mui-focusVisible': { outline: '2px solid', outlineColor: 'primary.dark' }
                  }}
                >
                  {formatPersianPlainNumber(cell.day)}
                </ButtonBase>
              );
            })}
          </Box>

          <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1, textAlign: 'center' }}>
            امروز: {formatJalaliDate(todayJalali.jy, todayJalali.jm, todayJalali.jd, { withWeekday: true })}
          </Typography>
        </Box>
      </Popover>
    </>
  );
}
