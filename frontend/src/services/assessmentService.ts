import { apiRequest } from './apiClient';

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
}

export interface AssessmentRequestPayload {
  text: string;
}

export interface SuggestedSpecialty {
  specialtyId: number;
  name: string;
}

export type NextStep = 'BOOK_APPOINTMENT' | 'EMERGENCY_CARE' | 'NONE';

export interface AssessmentResponse {
  id: number;
  text: string;
  suggestedSpecialty?: SuggestedSpecialty | null;
  isEmergency: boolean;
  emergencyMessage?: string | null;
  disclaimer?: string;
  nextStepSuggestion?: NextStep | null;
  usefulnessRating?: number | null;
  createdAt: string;
}

export interface VoiceAssessmentResponse {
  transcript: string;
  assessment: AssessmentResponse;
}

export const assessmentService = {
  createAssessment: (payload: AssessmentRequestPayload) =>
    apiRequest<AssessmentResponse>('/assessments', { method: 'POST', body: payload }),

  getHistory: (page = 0, size = 20) =>
    apiRequest<PageResponse<AssessmentResponse>>(`/assessments?page=${page}&size=${size}`),

  getById: (id: number) => apiRequest<AssessmentResponse>(`/assessments/${id}`),

  submitFeedback: (id: number, rating: number) =>
    apiRequest<AssessmentResponse>(`/assessments/${id}/feedback`, {
      method: 'POST',
      body: { rating }
    }),

  createFromAudio: (audioFile: File | Blob) => {
    const formData = new FormData();
    formData.append('audio', audioFile);
    return apiRequest<VoiceAssessmentResponse>('/assessments/voice', {
      method: 'POST',
      body: formData
    });
  },

  bookFromAssessment: (id: number, sessionType?: 'VIRTUAL' | 'IN_PERSON') => {
    const qs = sessionType ? `?sessionType=${encodeURIComponent(sessionType)}` : '';
    return apiRequest<unknown>(`/assessments/${id}/book${qs}`, { method: 'POST' });
  },

  deleteAssessment: (id: number) =>
    apiRequest<void>(`/assessments/${id}`, { method: 'DELETE' })
};
