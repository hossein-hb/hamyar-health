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

class FakeMediaRecorder {
  static instances: FakeMediaRecorder[] = [];
  state = 'inactive';
  mimeType = 'audio/webm';
  ondataavailable: ((event: { data: Blob }) => void) | null = null;
  onstop: (() => void) | null = null;
  start = vi.fn(() => {
    this.state = 'recording';
  });
  stop = vi.fn(() => {
    this.state = 'inactive';
    this.ondataavailable?.({
      data: new Blob([new Uint8Array([1, 2, 3])], { type: 'audio/webm' })
    });
    this.onstop?.();
  });

  constructor(public stream: unknown) {
    FakeMediaRecorder.instances.push(this);
  }
}

const proposalReply: AssistantReply = {
  state: 'PROPOSAL',
  message: 'بر اساس توضیحات شما، متخصص قلب مناسب است.',
  disclaimer: 'این راهنمایی تشخیص قطعی نیست.',
  proposal: {
    id: 41,
    status: 'DRAFT'
  },
  options: [
    {
      doctorId: 7,
      doctorName: 'دکتر نمونه',
      specialtyName: 'Cardiology',
      slotId: 99,
      startAt: '2026-12-16T08:30:00Z',
      endAt: '2026-12-16T09:00:00Z',
      sessionType: 'IN_PERSON',
      whenText: 'فردا صبح'
    }
  ]
};

const askReply: AssistantReply = {
  state: 'ASK',
  message: 'لطفاً مشکل خود را بیشتر توضیح دهید.',
  disclaimer: 'این راهنمایی تشخیص قطعی نیست.'
};

describe('AssistantPage voice appointment flow', () => {
  const onNavigate = vi.fn();
  const originalMediaDevices = Object.getOwnPropertyDescriptor(navigator, 'mediaDevices');

  beforeEach(() => {
    vi.restoreAllMocks();
    onNavigate.mockReset();
    FakeAudio.instances = [];
    FakeSpeechRecognition.latest = null;
    FakeMediaRecorder.instances = [];
    vi.stubGlobal('Audio', FakeAudio);
    URL.createObjectURL = vi.fn(() => 'blob:assistant-audio');
    URL.revokeObjectURL = vi.fn();
    const speechWindow = window as unknown as Record<string, unknown>;
    delete speechWindow.SpeechRecognition;
    delete speechWindow.webkitSpeechRecognition;
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    if (originalMediaDevices) {
      Object.defineProperty(navigator, 'mediaDevices', originalMediaDevices);
    } else {
      delete (navigator as unknown as Record<string, unknown>).mediaDevices;
    }
  });

  it('sends text, plays the spoken reply and confirms the selected proposal option', async () => {
    vi.spyOn(assistantService, 'chat').mockResolvedValue(proposalReply);
    vi.spyOn(assistantService, 'speech').mockResolvedValue(new Blob(['wav'], { type: 'audio/wav' }));
    const updateSpy = vi
      .spyOn(appointmentProposalService, 'updateBookingProposal')
      .mockResolvedValue({ id: 41, status: 'DRAFT' });
    const confirmSpy = vi
      .spyOn(appointmentProposalService, 'confirmBookingProposal')
      .mockResolvedValue({ id: 5 });

    render(<AssistantPage onNavigate={onNavigate} />);

    fireEvent.change(screen.getByPlaceholderText('پیام خود را بنویسید...'), {
      target: { value: 'از دیشب سردرد شدید دارم' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ارسال' }));

    await waitFor(() => {
      expect(assistantService.chat).toHaveBeenCalledWith([
        { role: 'user', content: 'از دیشب سردرد شدید دارم' }
      ]);
    });
    expect(await screen.findByText(proposalReply.message)).toBeDefined();
    await waitFor(() => {
      expect(assistantService.speech).toHaveBeenCalledWith(proposalReply.message);
      expect(FakeAudio.instances[0]?.play).toHaveBeenCalled();
    });
    expect(updateSpy).not.toHaveBeenCalled();
    expect(confirmSpy).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'تأیید این نوبت' }));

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

  it('uses browser fa-IR speech recognition and sends the recognized text', async () => {
    const speechWindow = window as unknown as Record<string, unknown>;
    speechWindow.SpeechRecognition = FakeSpeechRecognition;
    vi.spyOn(assistantService, 'chat').mockResolvedValue(askReply);
    vi.spyOn(assistantService, 'speech').mockResolvedValue(new Blob(['wav'], { type: 'audio/wav' }));

    render(<AssistantPage onNavigate={onNavigate} />);

    fireEvent.click(screen.getByRole('button', { name: 'ضبط صدا با میکروفن' }));
    const recognition = FakeSpeechRecognition.latest;
    expect(recognition).not.toBeNull();
    expect(recognition?.lang).toBe('fa-IR');
    expect(recognition?.start).toHaveBeenCalled();

    act(() => {
      recognition?.onresult?.({
        resultIndex: 0,
        results: [{ isFinal: true, 0: { transcript: 'یک نوبت قلب می‌خواهم' } }]
      });
      recognition?.onend?.();
    });

    await waitFor(() => {
      expect(assistantService.chat).toHaveBeenCalledWith([
        { role: 'user', content: 'یک نوبت قلب می‌خواهم' }
      ]);
    });
    expect(await screen.findByText(askReply.message)).toBeDefined();
  });

  it('keeps conversation context when switching from text to browser voice', async () => {
    const speechWindow = window as unknown as Record<string, unknown>;
    speechWindow.SpeechRecognition = FakeSpeechRecognition;
    const chatSpy = vi
      .spyOn(assistantService, 'chat')
      .mockResolvedValueOnce(askReply)
      .mockResolvedValueOnce(proposalReply);
    vi.spyOn(assistantService, 'speech').mockResolvedValue(new Blob(['wav'], { type: 'audio/wav' }));

    render(<AssistantPage onNavigate={onNavigate} />);

    fireEvent.change(screen.getByPlaceholderText('پیام خود را بنویسید...'), {
      target: { value: 'از دیشب سردرد دارم' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ارسال' }));
    expect(await screen.findByText(askReply.message)).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: 'ضبط صدا با میکروفن' }));
    const recognition = FakeSpeechRecognition.latest;
    act(() => {
      recognition?.onresult?.({
        resultIndex: 0,
        results: [{ isFinal: true, 0: { transcript: 'ویزیت قلب می‌خواهم' } }]
      });
      recognition?.onend?.();
    });

    await waitFor(() => {
      expect(chatSpy).toHaveBeenCalledTimes(2);
    });
    expect(chatSpy.mock.calls[1][0]).toEqual([
      { role: 'user', content: 'از دیشب سردرد دارم' },
      { role: 'assistant', content: askReply.message },
      { role: 'user', content: 'ویزیت قلب می‌خواهم' }
    ]);
  });

  it('stops previous speech and revokes its object URL when a new reply is spoken', async () => {
    const revokeSpy = vi.fn();
    URL.revokeObjectURL = revokeSpy;
    const secondReply: AssistantReply = { ...askReply, message: 'پاسخ دوم' };
    vi.spyOn(assistantService, 'chat')
      .mockResolvedValueOnce(askReply)
      .mockResolvedValueOnce(secondReply);
    vi.spyOn(assistantService, 'speech').mockResolvedValue(new Blob(['wav'], { type: 'audio/wav' }));

    render(<AssistantPage onNavigate={onNavigate} />);

    fireEvent.change(screen.getByPlaceholderText('پیام خود را بنویسید...'), {
      target: { value: 'اول' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ارسال' }));
    expect(await screen.findByText(askReply.message)).toBeDefined();
    await waitFor(() => {
      expect(FakeAudio.instances).toHaveLength(1);
    });

    fireEvent.change(screen.getByPlaceholderText('پیام خود را بنویسید...'), {
      target: { value: 'دوم' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ارسال' }));
    expect(await screen.findByText('پاسخ دوم')).toBeDefined();
    await waitFor(() => {
      expect(FakeAudio.instances).toHaveLength(2);
    });
    expect(FakeAudio.instances[0]?.pause).toHaveBeenCalled();
    expect(revokeSpy).toHaveBeenCalledWith('blob:assistant-audio');
  });

  it('falls back to recording and backend transcription when browser STT is unavailable', async () => {
    vi.stubGlobal('MediaRecorder', FakeMediaRecorder);
    const trackStop = vi.fn();
    Object.defineProperty(navigator, 'mediaDevices', {
      configurable: true,
      value: {
        getUserMedia: vi.fn().mockResolvedValue({
          getTracks: () => [{ stop: trackStop }]
        })
      }
    });
    const transcribeSpy = vi
      .spyOn(assistantService, 'transcribe')
      .mockResolvedValue({ transcript: 'از دیشب سردرد دارم' });
    vi.spyOn(assistantService, 'chat').mockResolvedValue(askReply);
    vi.spyOn(assistantService, 'speech').mockResolvedValue(new Blob(['wav'], { type: 'audio/wav' }));

    render(<AssistantPage onNavigate={onNavigate} />);

    const recordButton = screen.getByRole('button', { name: 'ضبط صدا و ارسال به سرور' });
    fireEvent.click(recordButton);
    await waitFor(() => {
      expect(FakeMediaRecorder.instances).toHaveLength(1);
    });
    expect(FakeMediaRecorder.instances[0]?.start).toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'پایان ضبط صدا' }));

    await waitFor(() => {
      expect(transcribeSpy).toHaveBeenCalledTimes(1);
    });
    const uploaded = transcribeSpy.mock.calls[0][0] as Blob;
    expect(uploaded instanceof Blob).toBe(true);
    await waitFor(() => {
      expect(assistantService.chat).toHaveBeenCalledWith([
        { role: 'user', content: 'از دیشب سردرد دارم' }
      ]);
    });
    expect(trackStop).toHaveBeenCalled();
  });

  it('shows a Persian error when TTS playback fails and keeps the text reply', async () => {
    vi.spyOn(assistantService, 'chat').mockResolvedValue(askReply);
    vi.spyOn(assistantService, 'speech').mockRejectedValue(new Error('خطا در تبدیل متن به گفتار.'));

    render(<AssistantPage onNavigate={onNavigate} />);

    fireEvent.change(screen.getByPlaceholderText('پیام خود را بنویسید...'), {
      target: { value: 'سردرد دارم' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'ارسال' }));

    expect(await screen.findByText(askReply.message)).toBeDefined();
    await waitFor(() => {
      expect(screen.getByRole('alert').textContent).toContain('خطا در تبدیل متن به گفتار.');
    });
  });
});
