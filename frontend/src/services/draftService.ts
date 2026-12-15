import { apiRequest } from './apiClient';

export interface SpecialtyRef {
  id: number;
  name: string;
}

export interface DoctorRef {
  id: number;
  name: string;
  specialty?: SpecialtyRef;
}

export interface SlotTime {
  id: number;
  startAt: string;
  endAt: string;
}

export type ProposalStatus = 'DRAFT' | 'CONFIRMED' | 'REJECTED' | 'EXPIRED';

export interface BookingProposal {
  id: number;
  status: ProposalStatus;
  specialty?: SpecialtyRef;
  doctor?: DoctorRef;
  slot?: SlotTime;
  sessionType?: 'VIRTUAL' | 'IN_PERSON';
  assessmentId?: number | null;
  appointmentId?: number | null;
  createdAt?: string;
}

export interface VoiceBookingResponse {
  transcript: string;
  proposal: BookingProposal;
}

export const appointmentProposalService = {
  createBookingProposalFromText: (text: string) =>
    apiRequest<VoiceBookingResponse>('/voice-assistant/appointments', {
      method: 'POST',
      body: { text }
    }),

  getBookingProposal: (proposalId: number) =>
    apiRequest<BookingProposal>(`/voice-assistant/appointments/${proposalId}`),

  updateBookingProposal: (
    proposalId: number,
    payload: { doctorId?: number; slotId?: number; sessionType?: 'VIRTUAL' | 'IN_PERSON' }
  ) =>
    apiRequest<BookingProposal>(`/voice-assistant/appointments/${proposalId}`, {
      method: 'PUT',
      body: payload
    }),

  confirmBookingProposal: (proposalId: number) =>
    apiRequest<unknown>(`/voice-assistant/appointments/${proposalId}/confirm`, {
      method: 'POST'
    }),

  rejectBookingProposal: (proposalId: number) =>
    apiRequest<void>(`/voice-assistant/appointments/${proposalId}`, { method: 'DELETE' })
};
