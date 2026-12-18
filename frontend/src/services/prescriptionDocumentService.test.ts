import { describe, it, expect, vi, beforeEach } from 'vitest';
import { prescriptionDocumentService } from './prescriptionDocumentService';
import { apiDownload, apiRequest } from './apiClient';

vi.mock('./apiClient', () => ({
  apiRequest: vi.fn(),
  apiDownload: vi.fn()
}));

const mockedRequest = vi.mocked(apiRequest);
const mockedDownload = vi.mocked(apiDownload);

describe('prescriptionDocumentService', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('lists prescription documents for one appointment', async () => {
    mockedRequest.mockResolvedValue([] as never);

    await prescriptionDocumentService.listByAppointment(501);

    expect(mockedRequest).toHaveBeenCalledWith('/appointments/501/prescription-documents');
  });

  it('uploads the file in the file multipart part', async () => {
    mockedRequest.mockResolvedValue({ id: 87 } as never);
    const file = new File(['%PDF-1.4'], 'prescription.pdf', { type: 'application/pdf' });

    await prescriptionDocumentService.upload(501, file);

    expect(mockedRequest).toHaveBeenCalledTimes(1);
    const [url, options] = mockedRequest.mock.calls[0];
    expect(url).toBe('/appointments/501/prescription-documents');
    expect(options?.method).toBe('POST');
    expect(options?.body).toBeInstanceOf(FormData);
    const formData = options?.body as FormData;
    expect(formData.get('file')).toBe(file);
  });

  it('downloads through the authorized binary endpoint', async () => {
    mockedDownload.mockResolvedValue({
      blob: new Blob(['%PDF-1.4']),
      fileName: 'prescription.pdf',
      contentType: 'application/pdf'
    });

    const result = await prescriptionDocumentService.downloadDocument(87);

    expect(mockedDownload).toHaveBeenCalledWith('/prescription-documents/87/download');
    expect(result.fileName).toBe('prescription.pdf');
  });
});
