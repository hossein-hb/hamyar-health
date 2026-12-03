import { describe, it, expect } from 'vitest';
import { ApiError } from '../services/apiClient';
import { extractErrorMessage, extractFieldErrors } from './errorUtils';

describe('errorUtils', () => {
  it('extracts message and fieldErrors from ApiError', () => {
    const err = new ApiError('اعتبارسنجی ناموفق بود.', 422, 'VAL-010', [
      { field: 'remindAt', message: 'زمان یادآور باید در آینده باشد.' },
      { field: 'title', message: 'عنوان الزامی است.' }
    ]);

    expect(extractErrorMessage(err)).toBe('اعتبارسنجی ناموفق بود.');
    expect(extractFieldErrors(err)).toEqual({
      remindAt: 'زمان یادآور باید در آینده باشد.',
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
});
