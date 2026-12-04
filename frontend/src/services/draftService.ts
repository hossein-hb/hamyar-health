import { apiRequest } from './apiClient';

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

export const appointmentProposalService = {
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
