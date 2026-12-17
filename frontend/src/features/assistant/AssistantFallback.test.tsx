import React from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import AssistantPage from './AssistantPage';
import { assistantService, AssistantReply } from '../../services/assistantService';
import { appointmentProposalService } from '../../services/draftService';

class FakeAudio {
  static instances: FakeAudio[] = [];
  src: string;
  onended: (() => void) | null = null;
  onerror: (() => void) | null = null;
  play = vi.fn().mockResolvedValue(undefined);
  pause = vi.fn();

  constructor(src: string) {
    this.src = src;
    FakeAudio.instances.push(this);
  }
}

class FakeSpeechRecognition {
  static latest: FakeSpeechRecognition | null = null;
  lang = '';
  continuous = false;
  interimResults = false;
  onresult: ((event: { resultIndex: number; results: ArrayLike<unknown> }) => void) | null = null;
  onerror: ((event: { error: string }) => void) | null = null;
  onend: (() => void) | null = null;
  start = vi.fn();
  stop = vi.fn();

  constructor() {
    FakeSpeechRecognition.latest = this;
  }
}

const fallbackAskReply: AssistantReply = {
  state: 'ASK',
  message: 'ترجیح می‌دهید ویزیت حضوری باشد یا آنلاین؟',
  disclaimer: 'این راهنمایی تشخیص قطعی نیست.',
  mode: 'FALLBACK'
};

const fallbackProposalReply: AssistantReply = {
  state: 'PROPOSAL',
  message: 'بر اساس توضیحات شما، متخصص مغز و اعصاب مناسب است.',
  disclaimer: 'این راهنمایی تشخیص قطعی نیست.',
  mode: 'FALLBACK',
  proposal: {
    id: 41,
    status: 'DRAFT'
  },
  options: [
    {
      doctorId: 7,
      doctorName: 'دکتر نمونه',
      specialtyName: 'Neurology',
      slotId: 99,
      startAt: '2026-12-16T08:30:00Z',
      endAt: '2026-12-16T09:00:00Z',
      sessionType: 'IN_PERSON',
      whenText: 'فردا صبح'
    }
  ]
};

describe('AssistantPage fallback modes', () => {
  const onNavigate = vi.fn();
  const originalMediaDevices = Object.getOwnPropertyDescriptor(navigator, 'mediaDevices');

  beforeEach(() => {
    vi.restoreAllMocks();
    onNavigate.mockReset();
    FakeAudio.instances = [];
    FakeSpeechRecognition.latest = null;
    vi.stubGlobal('Audio', FakeAudio);
    URL.createObjectURL = vi.fn(() => 'blob:assistant-audio');
    URL.revokeObjectURL = vi.fn();
    const speechWindow = window as unknown as Record<string, unknown>;
    delete speechWindow.SpeechRecognition;
    delete speechWindow.webkitSpeechRecognition;
    delete speechWindow.speechSynthesis;
    vi.stubGlobal('SpeechSynthesisUtterance', undefined);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    if (originalMediaDevices) {
      Object.defineProperty(navigator, 'mediaDevices', originalMediaDevices);
    } else {
      delete (navigator as unknown as Record<string, unknown>).mediaDevices;
    }
  });

  it('keeps voice interaction with browser STT and browser TTS when Gemini fails', async () => {
    const speechWindow = window as unknown as Record<string, unknown>;
    speechWindow.SpeechRecognition = FakeSpeechRecognition;
    const spoken: string[] = [];
    const speak = vi.fn((utterance: { text: string }) => {
      spoken.push(utterance.text);
    });
    speechWindow.speechSynthesis = { speak, cancel: vi.fn() };
    vi.stubGlobal(
      'SpeechSynthesisUtterance',
      class {
        text: string;
        lang = '';
        onend: (() => void) | null = null;
        onerror: (() => void) | null = null;
        constructor(text: string) {
          this.text = text;
        }
      }
    );
    const chatSpy = vi
      .spyOn(assistantService, 'chat')
      .mockResolvedValueOnce(fallbackProposalReply)
      .mockResolvedValueOnce(fallbackAskReply);
    vi.spyOn(assistantService, 'speech').mockRejectedValue(new Error('Gemini TTS unavailable'));
    const updateSpy = vi
      .spyOn(appointmentProposalService, 'updateBookingProposal')
      .mockResolvedValue({ id: 41, status: 'DRAFT' });
    const confirmSpy = vi
      .spyOn(appointmentProposalService, 'confirmBookingProposal')
      .mockResolvedValue({ id: 5 });

    const { container } = render(<AssistantPage onNavigate={onNavigate} />);

    fireEvent.click(screen.getByRole('button', { name: 'ضبط صدا با میکروفن' }));
    const recognition = FakeSpeechRecognition.latest;
    act(() => {
      recognition?.onresult?.({
        resultIndex: 0,
        results: [{ isFinal: true, 0: { transcript: 'سردرد دارم ویزیت آنلاین' } }]
      });
      recognition?.onend?.();
    });

    await waitFor(() => {
      expect(chatSpy).toHaveBeenCalledTimes(1);
    });
    expect(await screen.findByText(fallbackProposalReply.message)).toBeDefined();
    await waitFor(() => {
      expect(speak).toHaveBeenCalledWith(expect.objectContaining({ text: fallbackProposalReply.message }));
    });
    expect(container.querySelector('[data-mode="VOICE_FALLBACK"]')).not.toBeNull();
    expect(screen.queryByTestId('voice-unavailable-notice')).toBeNull();
    expect((screen.getByRole('button', { name: 'ضبط صدا با میکروفن' }) as HTMLButtonElement).disabled).toBe(false);

    fireEvent.click(await screen.findByRole('button', { name: 'تأیید این نوبت' }));
    await waitFor(() => {
      expect(updateSpy).toHaveBeenCalledWith(41, {
        doctorId: 7,
        slotId: 99,
        sessionType: 'IN_PERSON'
      });
      expect(confirmSpy).toHaveBeenCalledWith(41);
      expect(onNavigate).toHaveBeenCalledWith('my-schedule');
    });

    // The next voice turn continues the same conversation in fallback mode.
    fireEvent.click(screen.getByRole('button', { name: 'ضبط صدا با میکروفن' }));
    const second = FakeSpeechRecognition.latest;
    act(() => {
      second?.onresult?.({
        resultIndex: 0,
        results: [{ isFinal: true, 0: { transcript: 'حضوری' } }]
      });
      second?.onend?.();
    });
    await waitFor(() => {
      expect(chatSpy).toHaveBeenCalledTimes(2);
    });
    expect(chatSpy.mock.calls[1][0]).toEqual([
      { role: 'user', content: 'سردرد دارم ویزیت آنلاین' },
      { role: 'assistant', content: fallbackProposalReply.message },
      { role: 'user', content: 'حضوری' }
    ]);
  });

  it('switches to text-only mode when browser STT and Gemini are both unavailable', async () => {
    const chatSpy = vi.spyOn(assistantService, 'chat').mockResolvedValue(fallbackProposalReply);
    const updateSpy = vi
      .spyOn(appointmentProposalService, 'updateBookingProposal')
      .mockResolvedValue({ id: 41, status: 'DRAFT' });
    const confirmSpy = vi
      .spyOn(appointmentProposalService, 'confirmBookingProposal')
      .mockResolvedValue({ id: 5 });

    const { container } = render(<AssistantPage onNavigate={onNavigate} />);

    fireEvent.change(screen.getByPlaceholderText('پیام خود را بنویسید...'), {
      target: { value: 'سردرد دارم ویزیت آنلاین' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ارسال' }));

    expect(await screen.findByText(fallbackProposalReply.message)).toBeDefined();
    await waitFor(() => {
      expect(container.querySelector('[data-mode="TEXT_ONLY"]')).not.toBeNull();
    });
    expect(screen.getByTestId('voice-unavailable-notice').textContent)
      .toContain('ورود صوتی موقتاً در دسترس نیست');
    expect((screen.getByRole('button', { name: 'ضبط صدا با میکروفن' }) as HTMLButtonElement).disabled).toBe(true);
    expect(screen.queryByRole('button', { name: 'ضبط صدا و ارسال به سرور' })).toBeNull();
    expect(chatSpy).toHaveBeenCalledTimes(1);

    // Typing still works in text-only mode, and the proposal can be confirmed.
    fireEvent.change(screen.getByPlaceholderText('پیام خود را بنویسید...'), {
      target: { value: 'لطفاً ادامه بده' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ارسال' }));
    await waitFor(() => {
      expect(chatSpy).toHaveBeenCalledTimes(2);
    });

    fireEvent.click(await screen.findByRole('button', { name: 'تأیید این نوبت' }));
    await waitFor(() => {
      expect(updateSpy).toHaveBeenCalledWith(41, {
        doctorId: 7,
        slotId: 99,
        sessionType: 'IN_PERSON'
      });
      expect(confirmSpy).toHaveBeenCalledWith(41);
      expect(onNavigate).toHaveBeenCalledWith('my-schedule');
    });
  });

  it('does not resend messages or confirm proposals twice when fallback mode stays active', async () => {
    let resolveConfirm: ((value: { id: number }) => void) | null = null;
    const chatSpy = vi.spyOn(assistantService, 'chat').mockResolvedValue(fallbackProposalReply);
    const updateSpy = vi
      .spyOn(appointmentProposalService, 'updateBookingProposal')
      .mockResolvedValue({ id: 41, status: 'DRAFT' });
    const confirmSpy = vi
      .spyOn(appointmentProposalService, 'confirmBookingProposal')
      .mockImplementation(() => new Promise((resolve) => {
        resolveConfirm = resolve;
      }));

    const { container } = render(<AssistantPage onNavigate={onNavigate} />);

    fireEvent.change(screen.getByPlaceholderText('پیام خود را بنویسید...'), {
      target: { value: 'سردرد دارم ویزیت آنلاین' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ارسال' }));
    expect(await screen.findByText(fallbackProposalReply.message)).toBeDefined();
    await waitFor(() => {
      expect(container.querySelector('[data-mode="TEXT_ONLY"]')).not.toBeNull();
    });
    expect(chatSpy).toHaveBeenCalledTimes(1);

    const confirmButton = await screen.findByRole('button', { name: 'تأیید این نوبت' });
    fireEvent.click(confirmButton);
    fireEvent.click(confirmButton);

    await waitFor(() => {
      expect(confirmSpy).toHaveBeenCalledTimes(1);
    });
    expect(updateSpy).toHaveBeenCalledTimes(1);
    expect(chatSpy).toHaveBeenCalledTimes(1);

    await act(async () => {
      resolveConfirm?.({ id: 5 });
    });
    await waitFor(() => {
      expect(onNavigate).toHaveBeenCalledWith('my-schedule');
    });
  });

  it('recovers to AI mode without resetting the conversation', async () => {
    vi.spyOn(assistantService, 'chat')
      .mockResolvedValueOnce(fallbackAskReply)
      .mockResolvedValueOnce({
        ...fallbackAskReply,
        message: 'پاسخ هوش مصنوعی',
        mode: 'AI'
      });
    vi.spyOn(assistantService, 'speech').mockResolvedValue(new Blob(['wav'], { type: 'audio/wav' }));

    const { container } = render(<AssistantPage onNavigate={onNavigate} />);

    fireEvent.change(screen.getByPlaceholderText('پیام خود را بنویسید...'), {
      target: { value: 'سردرد دارم' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ارسال' }));
    expect(await screen.findByText(fallbackAskReply.message)).toBeDefined();
    await waitFor(() => {
      expect(container.querySelector('[data-mode="TEXT_ONLY"]')).not.toBeNull();
    });

    fireEvent.change(screen.getByPlaceholderText('پیام خود را بنویسید...'), {
      target: { value: 'آنلاین' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ارسال' }));
    expect(await screen.findByText('پاسخ هوش مصنوعی')).toBeDefined();
    await waitFor(() => {
      expect(container.querySelector('[data-mode="AI"]')).not.toBeNull();
    });
    // Earlier messages are still shown after recovery.
    expect(screen.getByText('سردرد دارم')).toBeDefined();
    expect(screen.getByText(fallbackAskReply.message)).toBeDefined();
  });

  it('completes an AI-mode browser-STT conversation and confirms the proposal', async () => {
    const speechWindow = window as unknown as Record<string, unknown>;
    speechWindow.SpeechRecognition = FakeSpeechRecognition;
    vi.spyOn(assistantService, 'speech')
      .mockResolvedValue(new Blob(['wav'], { type: 'audio/wav' }));
    const aiAskReply: AssistantReply = {
      ...fallbackAskReply,
      message: 'ویزیت حضوری یا آنلاین؟',
      mode: 'AI'
    };
    const aiProposalReply: AssistantReply = { ...fallbackProposalReply, mode: 'AI' };
    const chatSpy = vi
      .spyOn(assistantService, 'chat')
      .mockResolvedValueOnce(aiAskReply)
      .mockResolvedValueOnce(aiProposalReply);
    const updateSpy = vi
      .spyOn(appointmentProposalService, 'updateBookingProposal')
      .mockResolvedValue({ id: 41, status: 'DRAFT' });
    const confirmSpy = vi
      .spyOn(appointmentProposalService, 'confirmBookingProposal')
      .mockResolvedValue({ id: 5 });

    const { container } = render(<AssistantPage onNavigate={onNavigate} />);

    fireEvent.click(screen.getByRole('button', { name: 'ضبط صدا با میکروفن' }));
    const first = FakeSpeechRecognition.latest;
    act(() => {
      first?.onresult?.({
        resultIndex: 0,
        results: [{ isFinal: true, 0: { transcript: 'سردرد دارم' } }]
      });
      first?.onend?.();
    });
    expect(await screen.findByText(aiAskReply.message)).toBeDefined();
    await waitFor(() => {
      expect(chatSpy).toHaveBeenCalledTimes(1);
    });
    expect(container.querySelector('[data-mode="AI"]')).not.toBeNull();

    fireEvent.click(screen.getByRole('button', { name: 'ضبط صدا با میکروفن' }));
    const second = FakeSpeechRecognition.latest;
    act(() => {
      second?.onresult?.({
        resultIndex: 0,
        results: [{ isFinal: true, 0: { transcript: 'حضوری' } }]
      });
      second?.onend?.();
    });
    expect(await screen.findByText(aiProposalReply.message)).toBeDefined();
    await waitFor(() => {
      expect(chatSpy).toHaveBeenCalledTimes(2);
    });
    expect(chatSpy.mock.calls[1][0]).toEqual([
      { role: 'user', content: 'سردرد دارم' },
      { role: 'assistant', content: aiAskReply.message },
      { role: 'user', content: 'حضوری' }
    ]);

    fireEvent.click(await screen.findByRole('button', { name: 'تأیید این نوبت' }));
    await waitFor(() => {
      expect(updateSpy).toHaveBeenCalledWith(41, {
        doctorId: 7,
        slotId: 99,
        sessionType: 'IN_PERSON'
      });
      expect(confirmSpy).toHaveBeenCalledWith(41);
      expect(onNavigate).toHaveBeenCalledWith('my-schedule');
    });
  });
});
