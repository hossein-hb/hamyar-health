import { apiRequest } from './apiClient';
import { PageResponse } from './appointmentService';

export interface AssessmentRequestPayload {
  symptomsText: string;
  durationDays?: number;
  severity?: 'MILD' | 'MODERATE' | 'SEVERE';
  additionalNotes?: string;
}

export interface AssessmentResponse {
  id: number;
  symptomsText: string;
  recommendedSpecialtyId?: number;
  recommendedSpecialtyName?: string;
  urgencyLevel?: 'LOW' | 'MEDIUM' | 'HIGH' | 'EMERGENCY';
  guidanceText?: string;
  disclaimer?: string;
  createdAt: string;
  feedbackRating?: number;
}

export const assessmentService = {
  createAssessment: (payload: AssessmentRequestPayload) =>
    apiRequest<AssessmentResponse>('/assessments', { method: 'POST', body: payload }),

  getHistory: (page = 0, size = 10) =>
    apiRequest<PageResponse<AssessmentResponse>>(`/assessments?page=${page}&size=${size}`),

  getById: (id: number) => apiRequest<AssessmentResponse>(`/assessments/${id}`),

  submitFeedback: (id: number, rating: number, comment?: string) =>
    apiRequest<AssessmentResponse>(`/assessments/${id}/feedback`, {
      method: 'POST',
      body: { rating, comment }
    }),

  createFromAudio: (audioFile: File | Blob) => {
    const formData = new FormData();
    formData.append('audio', audioFile);
    return apiRequest<AssessmentResponse>('/assessments/voice', {
      method: 'POST',
      body: formData
    });
  },

  bookFromAssessment: (id: number, payload: { slotId: number; visitType?: string; notes?: string }) =>
    apiRequest<unknown>(`/assessments/${id}/book`, {
      method: 'POST',
      body: payload
    }),

  deleteAssessment: (id: number) =>
    apiRequest<void>(`/assessments/${id}`, { method: 'DELETE' })
};
