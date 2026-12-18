import { apiDownload, apiRequest, type DownloadedFile } from './apiClient';

export interface MedicalDocument {
  id: number;
  appointmentId: number;
  fileName: string;
  mimeType: 'application/pdf' | 'image/jpeg' | 'image/png' | string;
  fileSize: number;
  uploadedAt: string;
}

export const medicalDocumentService = {
  listByAppointment: (appointmentId: number) =>
    apiRequest<MedicalDocument[]>(`/appointments/${appointmentId}/documents`),

  upload: (appointmentId: number, file: File | Blob) => {
    const formData = new FormData();
    formData.append('file', file);
    return apiRequest<MedicalDocument>(`/appointments/${appointmentId}/documents`, {
      method: 'POST',
      body: formData
    });
  },

  getDocument: (documentId: number) =>
    apiRequest<MedicalDocument>(`/documents/${documentId}`),

  downloadDocument: (documentId: number): Promise<DownloadedFile> =>
    apiDownload(`/documents/${documentId}/download`)
};
