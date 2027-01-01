import { describe, expect, it } from 'vitest';
import {
  MEDICAL_LICENSE_HELPER_TEXT,
  PHONE_HELPER_TEXT,
  isValidIranPhone,
  isValidMedicalLicense,
  normalizePhone
} from './validation';

describe('validation formats', () => {
  it('accepts an Iranian phone with 11 digits starting with 0 and rejects other lengths', () => {
    expect(isValidIranPhone('09123456789')).toBe(true);
    expect(isValidIranPhone('۰۹۱۲۳۴۵۶۷۸۹')).toBe(true);
    expect(isValidIranPhone('0912345678')).toBe(false);
  });

  it('normalizes spaces, hyphens, and Persian digits in a phone number', () => {
    expect(normalizePhone(' ۰۹۱۲ ۳۴۵-۶۷۸۹ ')).toBe('09123456789');
    expect(normalizePhone('0912 345 6789')).toBe('09123456789');
  });

  it('accepts medical licenses with 5 to 20 letters, digits, or hyphens', () => {
    expect(isValidMedicalLicense('1234')).toBe(false);
    expect(isValidMedicalLicense('12345')).toBe(true);
    expect(isValidMedicalLicense('LIC-12345')).toBe(true);
    expect(isValidMedicalLicense('1'.repeat(20))).toBe(true);
    expect(isValidMedicalLicense('1'.repeat(21))).toBe(false);
    expect(isValidMedicalLicense('license 123')).toBe(false);
  });

  it('describes the expected phone and medical-license formats in Persian', () => {
    expect(PHONE_HELPER_TEXT).toContain('۱۱ رقم');
    expect(MEDICAL_LICENSE_HELPER_TEXT).toContain('۵ تا ۲۰');
  });
});
