import { describe, it, expect, vi, beforeEach } from 'vitest';
import { medicalDocumentService } from './medicalDocumentService';
import { apiDownload, apiRequest } from './apiClient';

vi.mock('./apiClient', () => ({
  apiRequest: vi.fn(),
  apiDownload: vi.fn()
}));

const mockedRequest = vi.mocked(apiRequest);
const mockedDownload = vi.mocked(apiDownload);

describe('medicalDocumentService', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('lists documents for one appointment', async () => {
    mockedRequest.mockResolvedValue([] as never);

    await medicalDocumentService.listByAppointment(501);

    expect(mockedRequest).toHaveBeenCalledWith('/appointments/501/documents');
  });

  it('uploads the file in the file multipart part', async () => {
    mockedRequest.mockResolvedValue({ id: 77 } as never);
    const file = new File(['%PDF-1.4'], 'test.pdf', { type: 'application/pdf' });

    await medicalDocumentService.upload(501, file);

    expect(mockedRequest).toHaveBeenCalledTimes(1);
    const [url, options] = mockedRequest.mock.calls[0];
    expect(url).toBe('/appointments/501/documents');
    expect(options?.method).toBe('POST');
    expect(options?.body).toBeInstanceOf(FormData);
    const formData = options?.body as FormData;
    expect(formData.get('file')).toBe(file);
  });

  it('downloads through the authorized binary endpoint', async () => {
    mockedDownload.mockResolvedValue({
      blob: new Blob(['%PDF-1.4']),
      fileName: 'test.pdf',
      contentType: 'application/pdf'
    });

    const result = await medicalDocumentService.downloadDocument(77);

    expect(mockedDownload).toHaveBeenCalledWith('/documents/77/download');
    expect(result.fileName).toBe('test.pdf');
  });
});
