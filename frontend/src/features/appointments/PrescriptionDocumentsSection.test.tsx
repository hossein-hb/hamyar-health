import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import PrescriptionDocumentsSection from './PrescriptionDocumentsSection';
import { prescriptionDocumentService } from '../../services/prescriptionDocumentService';

vi.mock('../../services/prescriptionDocumentService', () => ({
  prescriptionDocumentService: {
    listByAppointment: vi.fn(),
    upload: vi.fn(),
    getDocument: vi.fn(),
    downloadDocument: vi.fn()
  }
}));

const mockedService = vi.mocked(prescriptionDocumentService);

const doc = {
  id: 87,
  appointmentId: 501,
  fileName: 'prescription.pdf',
  mimeType: 'application/pdf',
  fileSize: 1024,
  uploadedAt: '2026-12-18T10:00:00.000Z'
};

describe('PrescriptionDocumentsSection', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockedService.listByAppointment.mockResolvedValue([]);
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('shows upload controls for a doctor on a completed appointment', async () => {
    render(<PrescriptionDocumentsSection appointmentId={501} role="DOCTOR" status="COMPLETED" />);

    expect(await screen.findByTestId('prescriptions-empty')).toBeDefined();
    expect(screen.getByTestId('prescription-upload-area')).toBeDefined();
    expect(screen.getByTestId('prescription-upload-input')).toBeDefined();
    expect(mockedService.listByAppointment).toHaveBeenCalledWith(501);
  });

  it('hides upload controls for every non-completed appointment status', async () => {
    for (const status of ['PENDING', 'PENDING_PAYMENT', 'CONFIRMED', 'CANCELLED', 'EXPIRED'] as const) {
      render(<PrescriptionDocumentsSection appointmentId={501} role="DOCTOR" status={status} />);
      expect(await screen.findByTestId('prescriptions-empty')).toBeDefined();
      expect(screen.queryByTestId('prescription-upload-area')).toBeNull();
      cleanup();
    }
  });

  it('shows prescriptions and download actions to the patient without upload controls', async () => {
    mockedService.listByAppointment.mockResolvedValue([doc]);
    render(<PrescriptionDocumentsSection appointmentId={501} role="PATIENT" status="COMPLETED" />);

    expect(await screen.findByTestId('prescription-item-87')).toBeDefined();
    expect(screen.getByText('prescription.pdf')).toBeDefined();
    expect(screen.queryByTestId('prescription-upload-area')).toBeNull();
  });

  it('shows prescriptions and download actions to the assigned doctor view', async () => {
    mockedService.listByAppointment.mockResolvedValue([doc]);
    render(<PrescriptionDocumentsSection appointmentId={501} role="DOCTOR" status="COMPLETED" />);

    expect(await screen.findByTestId('prescription-item-87')).toBeDefined();
    expect(screen.getByTestId('prescription-upload-area')).toBeDefined();
    expect(screen.getByRole('button', { name: 'دریافت فایل' })).toBeDefined();
  });

  it('renders nothing and makes no request for unauthorized roles', async () => {
    render(<PrescriptionDocumentsSection appointmentId={501} role="ADMIN" status="COMPLETED" />);
    expect(screen.queryByTestId('prescription-documents-card')).toBeNull();
    expect(mockedService.listByAppointment).not.toHaveBeenCalled();
    cleanup();

    render(<PrescriptionDocumentsSection appointmentId={501} role={undefined} status="COMPLETED" />);
    expect(screen.queryByTestId('prescription-documents-card')).toBeNull();
    expect(mockedService.listByAppointment).not.toHaveBeenCalled();
  });

  it('lists prescriptions for a patient and lets an eligible doctor upload a valid PDF', async () => {
    mockedService.listByAppointment.mockResolvedValue([doc]);
    mockedService.upload.mockResolvedValue({
      ...doc,
      id: 88,
      fileName: 'new-prescription.pdf'
    });
    render(<PrescriptionDocumentsSection appointmentId={501} role="DOCTOR" status="COMPLETED" />);

    expect(await screen.findByTestId('prescription-item-87')).toBeDefined();
    const file = new File(['%PDF-1.4 test'], 'new-prescription.pdf', { type: 'application/pdf' });
    fireEvent.change(screen.getByTestId('prescription-upload-input'), {
      target: { files: [file] }
    });
    expect(screen.getByTestId('selected-prescription-name').textContent).toBe(
      'new-prescription.pdf'
    );

    fireEvent.click(screen.getByRole('button', { name: 'بارگذاری نسخه' }));

    await waitFor(() => {
      expect(mockedService.upload).toHaveBeenCalledWith(501, file);
    });
    expect(await screen.findByTestId('prescription-item-88')).toBeDefined();
    expect(screen.getByText('new-prescription.pdf')).toBeDefined();
    expect(screen.getByText('نسخه با موفقیت بارگذاری شد.')).toBeDefined();
  });

  it('rejects wrong file type and over-limit files before calling the backend', async () => {
    render(<PrescriptionDocumentsSection appointmentId={501} role="DOCTOR" status="COMPLETED" />);
    await screen.findByTestId('prescriptions-empty');

    const wrongType = new File(['<html></html>'], 'page.html', { type: 'text/html' });
    fireEvent.change(screen.getByTestId('prescription-upload-input'), {
      target: { files: [wrongType] }
    });
    fireEvent.click(screen.getByRole('button', { name: 'بارگذاری نسخه' }));
    expect(await screen.findByText('فقط فایل‌های PDF، JPEG و PNG مجاز هستند.')).toBeDefined();
    expect(mockedService.upload).not.toHaveBeenCalled();

    const empty = new File([], 'empty.pdf', { type: 'application/pdf' });
    fireEvent.change(screen.getByTestId('prescription-upload-input'), {
      target: { files: [empty] }
    });
    fireEvent.click(screen.getByRole('button', { name: 'بارگذاری نسخه' }));
    expect(await screen.findByText('فایل انتخاب‌شده خالی است.')).toBeDefined();
    expect(mockedService.upload).not.toHaveBeenCalled();

    const large = new File([new Uint8Array(10 * 1024 * 1024 + 1)], 'large.pdf', {
      type: 'application/pdf'
    });
    fireEvent.change(screen.getByTestId('prescription-upload-input'), {
      target: { files: [large] }
    });
    fireEvent.click(screen.getByRole('button', { name: 'بارگذاری نسخه' }));
    expect(
      await screen.findByText('حجم فایل نباید بیشتر از ۱۰ مگابایت باشد.')
    ).toBeDefined();
    expect(mockedService.upload).not.toHaveBeenCalled();
  });

  it('shows the backend upload error and keeps the existing list', async () => {
    mockedService.listByAppointment.mockResolvedValue([doc]);
    mockedService.upload.mockRejectedValue({
      status: 422,
      code: 'BIZ-010',
      message: 'حداکثر تعداد نسخه‌های مجاز برای هر نوبت ۱۰ فایل است'
    });
    render(<PrescriptionDocumentsSection appointmentId={501} role="DOCTOR" status="COMPLETED" />);

    expect(await screen.findByTestId('prescription-item-87')).toBeDefined();
    const file = new File(['%PDF-1.4 test'], 'new.pdf', { type: 'application/pdf' });
    fireEvent.change(screen.getByTestId('prescription-upload-input'), {
      target: { files: [file] }
    });
    fireEvent.click(screen.getByRole('button', { name: 'بارگذاری نسخه' }));

    expect(await screen.findByText('حداکثر تعداد نسخه‌های مجاز برای هر نوبت ۱۰ فایل است')).toBeDefined();
    expect(screen.getByTestId('prescription-item-87')).toBeDefined();
    expect(screen.queryByTestId('prescription-item-88')).toBeNull();
  });

  it('shows loading and list error states with retry', async () => {
    let resolveList: (value: typeof doc[]) => void = () => undefined;
    mockedService.listByAppointment.mockReturnValue(
      new Promise((resolve) => {
        resolveList = resolve;
      })
    );
    render(<PrescriptionDocumentsSection appointmentId={501} role="PATIENT" status="COMPLETED" />);
    expect(screen.getByTestId('prescriptions-loading')).toBeDefined();
    resolveList([]);
    expect(await screen.findByTestId('prescriptions-empty')).toBeDefined();
    cleanup();

    mockedService.listByAppointment.mockRejectedValueOnce({
      status: 404,
      code: 'RES-001',
      message: 'نوبت یافت نشد'
    });
    render(<PrescriptionDocumentsSection appointmentId={501} role="PATIENT" status="COMPLETED" />);
    expect(await screen.findByTestId('prescriptions-error')).toBeDefined();
    expect(screen.getByText('نوبت یافت نشد')).toBeDefined();

    mockedService.listByAppointment.mockResolvedValueOnce([doc]);
    fireEvent.click(screen.getByRole('button', { name: 'تلاش مجدد' }));
    expect(await screen.findByTestId('prescription-item-87')).toBeDefined();
  });

  it('lets the patient download a prescription', async () => {
    mockedService.listByAppointment.mockResolvedValue([doc]);
    mockedService.downloadDocument.mockResolvedValue({
      blob: new Blob(['%PDF-1.4'], { type: 'application/pdf' }),
      fileName: 'prescription.pdf',
      contentType: 'application/pdf'
    });
    const createObjectUrl = vi.fn(() => 'blob:patient-prescription-download');
    URL.createObjectURL = createObjectUrl;
    URL.revokeObjectURL = vi.fn();
    const clickSpy = vi
      .spyOn(HTMLAnchorElement.prototype, 'click')
      .mockImplementation(() => undefined);

    render(<PrescriptionDocumentsSection appointmentId={501} role="PATIENT" status="COMPLETED" />);
    expect(await screen.findByTestId('prescription-item-87')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'دریافت فایل' }));

    await waitFor(() => {
      expect(mockedService.downloadDocument).toHaveBeenCalledWith(87);
    });
    await waitFor(() => {
      expect(clickSpy).toHaveBeenCalled();
    });
    expect(createObjectUrl).toHaveBeenCalled();
  });

  it('lets the doctor download and shows a download error when authorization fails', async () => {
    mockedService.listByAppointment.mockResolvedValue([doc]);
    mockedService.downloadDocument.mockRejectedValue({
      status: 404,
      code: 'RES-001',
      message: 'نسخه‌ای یافت نشد'
    });

    render(<PrescriptionDocumentsSection appointmentId={501} role="DOCTOR" status="COMPLETED" />);
    expect(await screen.findByTestId('prescription-item-87')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'دریافت فایل' }));

    expect(await screen.findByText('نسخه‌ای یافت نشد')).toBeDefined();
    expect(screen.getByTestId('prescription-item-87')).toBeDefined();
  });
});
