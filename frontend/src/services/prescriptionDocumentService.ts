import { apiDownload, apiRequest, type DownloadedFile } from './apiClient';

export interface PrescriptionDocument {
  id: number;
  appointmentId: number;
  fileName: string;
  mimeType: 'application/pdf' | 'image/jpeg' | 'image/png' | string;
  fileSize: number;
  uploadedAt: string;
}

export const prescriptionDocumentService = {
  listByAppointment: (appointmentId: number) =>
    apiRequest<PrescriptionDocument[]>(`/appointments/${appointmentId}/prescription-documents`),

  upload: (appointmentId: number, file: File | Blob) => {
    const formData = new FormData();
    formData.append('file', file);
    return apiRequest<PrescriptionDocument>(`/appointments/${appointmentId}/prescription-documents`, {
      method: 'POST',
      body: formData
    });
  },

  getDocument: (documentId: number) =>
    apiRequest<PrescriptionDocument>(`/prescription-documents/${documentId}`),

  downloadDocument: (documentId: number): Promise<DownloadedFile> =>
    apiDownload(`/prescription-documents/${documentId}/download`)
};
