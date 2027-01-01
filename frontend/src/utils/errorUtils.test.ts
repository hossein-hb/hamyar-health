import { describe, it, expect } from 'vitest';
import { ApiError } from '../services/apiClient';
import { extractErrorMessage, extractFieldErrors } from './errorUtils';
import { MEDICAL_LICENSE_HELPER_TEXT, PHONE_HELPER_TEXT } from './validation';

describe('errorUtils', () => {
  it('extracts message and fieldErrors from ApiError', () => {
    const err = new ApiError('اعتبارسنجی ناموفق بود.', 422, 'VAL-010', [
      { field: 'email', message: 'ایمیل نامعتبر است.' },
      { field: 'title', message: 'عنوان الزامی است.' }
    ]);

    expect(extractErrorMessage(err)).toBe('اعتبارسنجی ناموفق بود.');
    expect(extractFieldErrors(err)).toEqual({
      email: 'ایمیل نامعتبر است.',
      title: 'عنوان الزامی است.'
    });
  });

  it('extracts message and fieldErrors from plain backend ErrorResponse object', () => {
    const plainErr = {
      status: 401,
      code: 'AUTH-004',
      message: 'حساب پزشک هنوز تایید نشده است.',
      fieldErrors: [{ field: 'email', message: 'ایمیل نامعتبر است.' }]
    };

    expect(extractErrorMessage(plainErr)).toBe('حساب پزشک هنوز تایید نشده است.');
    expect(extractFieldErrors(plainErr)).toEqual({ email: 'ایمیل نامعتبر است.' });
  });

  it('hides raw technical network errors behind Persian fallback', () => {
    const err = new TypeError('Failed to fetch');
    expect(extractErrorMessage(err, 'خطای پیش‌فرض')).toBe(
      'ارتباط با سرور برقرار نشد. اتصال اینترنت یا وضعیت سرور را بررسی کنید.'
    );
  });

  it('replaces raw regex and technical validation messages with readable Persian text', () => {
    const err = new ApiError('اطلاعات ارسالی معتبر نیست', 422, 'VAL-010', [
      { field: 'phone', message: 'must match "^0\\d{10}$"' },
      { field: 'licenseNumber', message: 'size must be between 5 and 20' }
    ]);

    expect(extractFieldErrors(err)).toEqual({
      phone: PHONE_HELPER_TEXT,
      licenseNumber: MEDICAL_LICENSE_HELPER_TEXT
    });
    expect(PHONE_HELPER_TEXT).toContain('۱۱ رقم');
    expect(MEDICAL_LICENSE_HELPER_TEXT).toContain('۵ تا ۲۰');
  });
});
