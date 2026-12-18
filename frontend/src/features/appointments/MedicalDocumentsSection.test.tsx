import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import MedicalDocumentsSection from './MedicalDocumentsSection';
import { medicalDocumentService } from '../../services/medicalDocumentService';

vi.mock('../../services/medicalDocumentService', () => ({
  medicalDocumentService: {
    listByAppointment: vi.fn(),
    upload: vi.fn(),
    getDocument: vi.fn(),
    downloadDocument: vi.fn()
  }
}));

const mockedService = vi.mocked(medicalDocumentService);

const futureStart = '2099-01-10T09:00:00.000Z';
const baseProps = {
  appointmentId: 501,
  role: 'PATIENT' as const,
  sessionType: 'VIRTUAL' as const,
  status: 'CONFIRMED' as const,
  startAt: futureStart
};

const doc = {
  id: 77,
  appointmentId: 501,
  fileName: 'test.pdf',
  mimeType: 'application/pdf',
  fileSize: 1024,
  uploadedAt: '2026-12-18T10:00:00.000Z'
};

describe('MedicalDocumentsSection', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockedService.listByAppointment.mockResolvedValue([]);
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('shows an empty state and upload controls for a patient virtual future visit', async () => {
    render(<MedicalDocumentsSection {...baseProps} />);

    expect(await screen.findByTestId('documents-empty')).toBeDefined();
    expect(screen.getByTestId('document-upload-area')).toBeDefined();
    expect(screen.getByTestId('document-upload-input')).toBeDefined();
    expect(mockedService.listByAppointment).toHaveBeenCalledWith(501);
  });

  it('lists documents for a patient and lets the patient upload a valid PDF', async () => {
    mockedService.upload.mockResolvedValue({
      ...doc,
      id: 78,
      fileName: 'new.pdf'
    });
    render(<MedicalDocumentsSection {...baseProps} />);

    expect(await screen.findByTestId('documents-empty')).toBeDefined();
    const file = new File(['%PDF-1.4 test'], 'new.pdf', { type: 'application/pdf' });
    fireEvent.change(screen.getByTestId('document-upload-input'), {
      target: { files: [file] }
    });
    expect(screen.getByTestId('selected-document-name').textContent).toBe('new.pdf');

    fireEvent.click(screen.getByRole('button', { name: 'بارگذاری مدرک' }));

    await waitFor(() => {
      expect(mockedService.upload).toHaveBeenCalledWith(501, file);
    });
    expect(await screen.findByTestId('document-item-78')).toBeDefined();
    expect(screen.getByText('new.pdf')).toBeDefined();
    expect(screen.getByText('مدرک پزشکی با موفقیت بارگذاری شد.')).toBeDefined();
  });

  it('rejects wrong file type and over-limit files before calling the backend', async () => {
    render(<MedicalDocumentsSection {...baseProps} />);
    await screen.findByTestId('documents-empty');

    const wrongType = new File(['<html></html>'], 'page.html', { type: 'text/html' });
    fireEvent.change(screen.getByTestId('document-upload-input'), {
      target: { files: [wrongType] }
    });
    fireEvent.click(screen.getByRole('button', { name: 'بارگذاری مدرک' }));
    expect(await screen.findByText('فقط فایل‌های PDF، JPEG و PNG مجاز هستند.')).toBeDefined();
    expect(mockedService.upload).not.toHaveBeenCalled();

    const large = new File([new Uint8Array(10 * 1024 * 1024 + 1)], 'large.pdf', {
      type: 'application/pdf'
    });
    fireEvent.change(screen.getByTestId('document-upload-input'), {
      target: { files: [large] }
    });
    fireEvent.click(screen.getByRole('button', { name: 'بارگذاری مدرک' }));
    expect(
      await screen.findByText('حجم فایل نباید بیشتر از ۱۰ مگابایت باشد.')
    ).toBeDefined();
    expect(mockedService.upload).not.toHaveBeenCalled();
  });

  it('shows the backend upload error and keeps the existing list', async () => {
    mockedService.listByAppointment.mockResolvedValue([doc]);
    mockedService.upload.mockRejectedValue({
      status: 404,
      code: 'RES-001',
      message: 'نوبت یافت نشد'
    });
    render(<MedicalDocumentsSection {...baseProps} />);

    expect(await screen.findByTestId('document-item-77')).toBeDefined();
    const file = new File(['%PDF-1.4 test'], 'new.pdf', { type: 'application/pdf' });
    fireEvent.change(screen.getByTestId('document-upload-input'), {
      target: { files: [file] }
    });
    fireEvent.click(screen.getByRole('button', { name: 'بارگذاری مدرک' }));

    expect(await screen.findByText('نوبت یافت نشد')).toBeDefined();
    expect(screen.getByTestId('document-item-77')).toBeDefined();
    expect(screen.queryByTestId('document-item-78')).toBeNull();
  });

  it('lets the doctor list and download documents without upload controls', async () => {
    mockedService.listByAppointment.mockResolvedValue([doc]);
    mockedService.downloadDocument.mockResolvedValue({
      blob: new Blob(['%PDF-1.4'], { type: 'application/pdf' }),
      fileName: 'test.pdf',
      contentType: 'application/pdf'
    });
    const createObjectUrl = vi.fn(() => 'blob:document-download');
    const revokeObjectUrl = vi.fn();
    URL.createObjectURL = createObjectUrl;
    URL.revokeObjectURL = revokeObjectUrl;
    const clickSpy = vi
      .spyOn(HTMLAnchorElement.prototype, 'click')
      .mockImplementation(() => undefined);

    render(
      <MedicalDocumentsSection
        {...baseProps}
        role="DOCTOR"
      />
    );

    expect(await screen.findByTestId('document-item-77')).toBeDefined();
    expect(screen.queryByTestId('document-upload-area')).toBeNull();
    expect(screen.getByText('test.pdf')).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: 'دریافت فایل' }));
    await waitFor(() => {
      expect(mockedService.downloadDocument).toHaveBeenCalledWith(77);
    });
    await waitFor(() => {
      expect(clickSpy).toHaveBeenCalled();
    });
    expect(createObjectUrl).toHaveBeenCalled();
  });

  it('shows a download error when authorization fails', async () => {
    mockedService.listByAppointment.mockResolvedValue([doc]);
    mockedService.downloadDocument.mockRejectedValue({
      status: 404,
      code: 'RES-001',
      message: 'مدرک پزشکی یافت نشد'
    });
    render(<MedicalDocumentsSection {...baseProps} role="DOCTOR" />);

    expect(await screen.findByTestId('document-item-77')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'دریافت فایل' }));

    expect(await screen.findByText('مدرک پزشکی یافت نشد')).toBeDefined();
  });

  it('shows list errors with retry', async () => {
    mockedService.listByAppointment
      .mockRejectedValueOnce({ status: 500, message: 'خطای سرور' })
      .mockResolvedValueOnce([doc]);
    render(<MedicalDocumentsSection {...baseProps} />);

    expect(await screen.findByTestId('documents-error')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'تلاش مجدد' }));
    expect(await screen.findByTestId('document-item-77')).toBeDefined();
  });

  it('hides upload for in-person, completed or past appointments', async () => {
    for (const props of [
      { ...baseProps, sessionType: 'IN_PERSON' as const },
      { ...baseProps, status: 'COMPLETED' as const },
      { ...baseProps, startAt: '2020-01-10T09:00:00.000Z' }
    ]) {
      render(<MedicalDocumentsSection {...props} />);
      expect(await screen.findByTestId('documents-empty')).toBeDefined();
      expect(screen.queryByTestId('document-upload-area')).toBeNull();
      cleanup();
    }
  });

  it('allows a patient to download an uploaded document', async () => {
    mockedService.listByAppointment.mockResolvedValue([doc]);
    mockedService.downloadDocument.mockResolvedValue({
      blob: new Blob(['%PDF-1.4'], { type: 'application/pdf' }),
      fileName: 'test.pdf',
      contentType: 'application/pdf'
    });
    URL.createObjectURL = vi.fn(() => 'blob:patient-download');
    URL.revokeObjectURL = vi.fn();
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);

    render(<MedicalDocumentsSection {...baseProps} />);
    expect(await screen.findByTestId('document-item-77')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'دریافت فایل' }));

    await waitFor(() => {
      expect(mockedService.downloadDocument).toHaveBeenCalledWith(77);
    });
  });
});
