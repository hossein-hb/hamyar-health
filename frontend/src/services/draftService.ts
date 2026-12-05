import { apiRequest } from './apiClient';

export interface ReminderDraftResponse {
  id: number;
  title: string;
  description?: string | null;
  remindAt: string;
  type: 'APPOINTMENT' | 'PREPARATION' | string;
  status: string;
  rawText?: string | null;
  createdAt?: string;
}

export interface BookingProposalResponse {
  id: number;
  status: 'DRAFT' | 'CONFIRMED' | 'EXPIRED' | 'CANCELLED' | string;
  doctorId?: number | null;
  doctorName?: string | null;
  specialtyName?: string | null;
  slotId?: number | null;
  slotStartsAt?: string | null;
  visitType?: 'IN_PERSON' | 'ONLINE' | string;
  rawText?: string | null;
  createdAt?: string;
}

export const draftService = {
  createDraftFromText: (text: string) =>
    apiRequest<ReminderDraftResponse>('/requests/text', {
      method: 'POST',
      body: { text }
    }),

  createDraftFromAudio: (audioFile: File | Blob) => {
    const formData = new FormData();
    formData.append('audio', audioFile);
    return apiRequest<ReminderDraftResponse>('/requests/voice', {
      method: 'POST',
      body: formData
    });
  },

  getDraft: (id: number) => apiRequest<ReminderDraftResponse>(`/drafts/${id}`),

  updateDraft: (
    id: number,
    payload: { title?: string; description?: string; remindAt?: string; type?: string }
  ) =>
    apiRequest<ReminderDraftResponse>(`/drafts/${id}`, {
      method: 'PUT',
      body: payload
    }),

  rejectDraft: (id: number) =>
    apiRequest<void>(`/drafts/${id}`, { method: 'DELETE' }),

  confirmDraft: (id: number) =>
    apiRequest<ReminderDraftResponse>(`/drafts/${id}/confirm`, { method: 'POST' }),

  createBookingProposalFromText: (text: string) =>
    apiRequest<BookingProposalResponse>('/voice-assistant/appointments', {
      method: 'POST',
      body: { text }
    }),

  getBookingProposal: (proposalId: number) =>
    apiRequest<BookingProposalResponse>(`/voice-assistant/appointments/${proposalId}`),

  confirmBookingProposal: (proposalId: number) =>
    apiRequest<BookingProposalResponse>(`/voice-assistant/appointments/${proposalId}/confirm`, {
      method: 'POST'
    })
};
