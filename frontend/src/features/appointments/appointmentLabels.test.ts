import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import {
  appointmentDateKey,
  appointmentDayLabel,
  formatAppointmentDate,
  formatAppointmentTime
} from './appointmentLabels';

describe('appointment date formatting in the Tehran time zone', () => {
  const originalTimeZone = process.env.TZ;

  beforeAll(() => {
    process.env.TZ = 'America/New_York';
  });

  afterAll(() => {
    process.env.TZ = originalTimeZone;
  });

  it('formats a UTC instant by the Tehran calendar day and clock, not the browser zone', () => {
    const iso = '2026-12-17T21:30:00.000Z';

    expect(appointmentDateKey(iso)).toBe('2026-12-18');
    expect(formatAppointmentDate(iso)).toBe(
      new Date(iso).toLocaleDateString('fa-IR-u-ca-persian', {
        weekday: 'long',
        year: 'numeric',
        month: 'long',
        day: 'numeric',
        timeZone: 'Asia/Tehran'
      })
    );
    expect(formatAppointmentTime(iso)).toBe(
      new Date(iso).toLocaleTimeString('fa-IR-u-ca-persian', {
        hour: '2-digit',
        minute: '2-digit',
        timeZone: 'Asia/Tehran'
      })
    );
    expect(formatAppointmentDate(iso)).not.toBe(
      new Date(iso).toLocaleDateString('fa-IR', {
        weekday: 'long',
        year: 'numeric',
        month: 'long',
        day: 'numeric'
      })
    );
  });

  it('labels a Tehran day key independently of the browser zone', () => {
    expect(appointmentDayLabel('2026-12-18')).toBe(
      new Date('2026-12-18T12:00:00Z').toLocaleDateString('fa-IR-u-ca-persian', {
        weekday: 'short',
        day: 'numeric',
        month: 'short',
        timeZone: 'UTC'
      })
    );
  });
});
