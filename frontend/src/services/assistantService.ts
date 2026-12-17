import { apiRequest, csrfFetch, API_BASE_URL, ApiError } from './apiClient';

export interface AssistantTurn {
  role: 'user' | 'assistant';
  content: string;
}

export interface AssistantOption {
  doctorId: number;
  doctorName: string;
  specialtyName?: string;
  slotId: number;
  startAt: string;
  endAt: string;
  sessionType: 'VIRTUAL' | 'IN_PERSON' | 'BOTH';
  whenText?: string;
}

export interface AssistantReply {
  state: 'ASK' | 'PROPOSAL' | 'NO_AVAILABILITY' | 'EMERGENCY';
  message: string;
  disclaimer: string;
  proposal?: import('./draftService').BookingProposal;
  options?: AssistantOption[];
  mode?: 'AI' | 'FALLBACK';
}

export interface TranscriptResponse {
  transcript: string;
}

export const assistantService = {
  chat: (history: AssistantTurn[]) =>
    apiRequest<AssistantReply>('/voice-assistant/chat', {
      method: 'POST',
      body: { history }
    }),

  speech: async (text: string) => {
    const res = await csrfFetch(`${API_BASE_URL}/voice-assistant/speech`, {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ text })
    });
    if (!res.ok) {
      let message = 'خطا در تبدیل متن به گفتار.';
      try {
        const data = await res.json();
        if (data && typeof data.message === 'string' && data.message.trim()) {
          message = data.message.trim();
        }
      } catch {
        // Keep the default message when the error body is not JSON.
      }
      throw new ApiError(message, res.status);
    }
    return res.blob();
  },

  /** Backend speech-to-text fallback for a recorded audio clip. */
  transcribe: (audio: Blob) => {
    const formData = new FormData();
    const fileName = audio.type.includes('wav')
      ? 'voice.wav'
      : audio.type.includes('ogg')
      ? 'voice.ogg'
      : 'voice.webm';
    formData.append('audio', audio, fileName);
    return apiRequest<TranscriptResponse>('/voice-assistant/transcribe', {
      method: 'POST',
      body: formData
    });
  }
};
