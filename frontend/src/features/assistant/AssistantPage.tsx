import React, { useEffect, useMemo, useRef, useState } from 'react';
import { Alert, Box, Button, Card, CardContent, Chip, CircularProgress, Stack, TextField, Typography } from '@mui/material';
import { assistantService, AssistantOption, AssistantReply, AssistantTurn } from '../../services/assistantService';
import { appointmentProposalService } from '../../services/draftService';
import { extractErrorMessage } from '../../utils/errorUtils';
import { formatDateTime } from '../tickets/ticketLabels';

interface AssistantPageProps {
  onNavigate?: (screenId: string) => void;
}

const SESSION_TYPE_LABEL: Record<string, string> = {
  VIRTUAL: 'ویزیت آنلاین',
  IN_PERSON: 'مراجعه حضوری',
  BOTH: 'حضوری یا آنلاین',
};

type InteractionMode = 'AI' | 'VOICE_FALLBACK' | 'TEXT_ONLY';

interface BrowserSpeechResult {
  readonly isFinal: boolean;
  readonly 0: { transcript: string };
}

interface BrowserSpeechResultEvent {
  resultIndex: number;
  results: ArrayLike<BrowserSpeechResult>;
}

interface BrowserSpeechRecognition {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  onresult: ((event: BrowserSpeechResultEvent) => void) | null;
  onerror: ((event: { error: string }) => void) | null;
  onend: (() => void) | null;
  start(): void;
  stop(): void;
}

type BrowserSpeechRecognitionCtor = new () => BrowserSpeechRecognition;

function getSpeechRecognitionCtor(): BrowserSpeechRecognitionCtor | null {
  if (typeof window === 'undefined') return null;
  const w = window as unknown as {
    SpeechRecognition?: BrowserSpeechRecognitionCtor;
    webkitSpeechRecognition?: BrowserSpeechRecognitionCtor;
  };
  return w.SpeechRecognition || w.webkitSpeechRecognition || null;
}

/** Converts a recorded clip to 16 kHz mono WAV so the Gemini fallback accepts it. */
async function toWavBlob(blob: Blob): Promise<Blob> {
  const w = window as unknown as {
    AudioContext?: typeof AudioContext;
    webkitAudioContext?: typeof AudioContext;
  };
  const AudioCtx = w.AudioContext || w.webkitAudioContext;
  if (!AudioCtx || typeof OfflineAudioContext === 'undefined') return blob;
  const ctx = new AudioCtx();
  try {
    const decoded = await ctx.decodeAudioData(await blob.arrayBuffer());
    const targetRate = 16000;
    const frameCount = Math.max(1, Math.ceil(decoded.duration * targetRate));
    const offline = new OfflineAudioContext(1, frameCount, targetRate);
    const source = offline.createBufferSource();
    source.buffer = decoded;
    source.connect(offline.destination);
    source.start();
    const rendered = await offline.startRendering();
    const samples = rendered.getChannelData(0);
    const buffer = new ArrayBuffer(44 + samples.length * 2);
    const view = new DataView(buffer);
    const writeString = (offset: number, text: string) => {
      for (let i = 0; i < text.length; i += 1) view.setUint8(offset + i, text.charCodeAt(i));
    };
    writeString(0, 'RIFF');
    view.setUint32(4, 36 + samples.length * 2, true);
    writeString(8, 'WAVE');
    writeString(12, 'fmt ');
    view.setUint32(16, 16, true);
    view.setUint16(20, 1, true);
    view.setUint16(22, 1, true);
    view.setUint32(24, targetRate, true);
    view.setUint32(28, targetRate * 2, true);
    view.setUint16(32, 2, true);
    view.setUint16(34, 16, true);
    writeString(36, 'data');
    view.setUint32(40, samples.length * 2, true);
    for (let i = 0; i < samples.length; i += 1) {
      const sample = Math.max(-1, Math.min(1, samples[i]));
      view.setInt16(44 + i * 2, sample < 0 ? sample * 0x8000 : sample * 0x7fff, true);
    }
    return new Blob([new Uint8Array(buffer)], { type: 'audio/wav' });
  } catch {
    return blob;
  } finally {
    void ctx.close?.();
  }
}

export default function AssistantPage({ onNavigate }: AssistantPageProps) {
  const [input, setInput] = useState('');
  const [messages, setMessages] = useState<AssistantTurn[]>([]);
  const [reply, setReply] = useState<AssistantReply | null>(null);
  const [loading, setLoading] = useState(false);
  const [speaking, setSpeaking] = useState(false);
  const [listening, setListening] = useState(false);
  const [recording, setRecording] = useState(false);
  const [voiceStatus, setVoiceStatus] = useState('');
  const [browserSttFailed, setBrowserSttFailed] = useState(false);
  const [geminiFallback, setGeminiFallback] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [confirmingOption, setConfirmingOption] = useState<number | null>(null);
  const lastReplyRef = useRef<AssistantReply | null>(null);
  const messagesRef = useRef<AssistantTurn[]>([]);
  const recognitionRef = useRef<BrowserSpeechRecognition | null>(null);
  const recorderRef = useRef<MediaRecorder | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const chunksRef = useRef<Blob[]>([]);
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const audioUrlRef = useRef<string | null>(null);
  const mountedRef = useRef(true);
  const loadingRef = useRef(false);
  const confirmingRef = useRef(false);
  const startingRecordingRef = useRef(false);
  const speechRequestIdRef = useRef(0);
  const speechRecognitionSupported = useMemo(() => getSpeechRecognitionCtor() !== null, []);
  const browserSttUnavailable = !speechRecognitionSupported || browserSttFailed;
  const interactionMode: InteractionMode = geminiFallback
    ? browserSttUnavailable
      ? 'TEXT_ONLY'
      : 'VOICE_FALLBACK'
    : 'AI';

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      speechRequestIdRef.current += 1;
      if (recognitionRef.current) {
        const recognition = recognitionRef.current;
        recognition.onresult = null;
        recognition.onerror = null;
        recognition.onend = null;
        try {
          recognition.stop();
        } catch {
          // Recognition already ended.
        }
        recognitionRef.current = null;
      }
      if (recorderRef.current && recorderRef.current.state !== 'inactive') {
        recorderRef.current.onstop = null;
        recorderRef.current.stop();
      }
      streamRef.current?.getTracks().forEach((track) => track.stop());
      if (audioRef.current) audioRef.current.pause();
      if (audioUrlRef.current) URL.revokeObjectURL(audioUrlRef.current);
      if (typeof window !== 'undefined' && window.speechSynthesis) {
        try {
          window.speechSynthesis.cancel();
        } catch {
          // Browser speech synthesis already stopped.
        }
      }
    };
  }, []);

  const stopAudio = () => {
    speechRequestIdRef.current += 1;
    if (audioRef.current) {
      audioRef.current.pause();
      audioRef.current = null;
    }
    if (audioUrlRef.current) {
      URL.revokeObjectURL(audioUrlRef.current);
      audioUrlRef.current = null;
    }
    if (typeof window !== 'undefined' && window.speechSynthesis) {
      try {
        window.speechSynthesis.cancel();
      } catch {
        // Browser speech synthesis already stopped.
      }
    }
  };

  /** Browser speech synthesis keeps voice output working when Gemini TTS is unavailable. */
  const speakWithBrowser = (text: string): boolean => {
    if (typeof window === 'undefined' || typeof SpeechSynthesisUtterance === 'undefined'
      || !window.speechSynthesis) {
      return false;
    }
    try {
      const synth = window.speechSynthesis;
      synth.cancel();
      const requestId = speechRequestIdRef.current;
      const utterance = new SpeechSynthesisUtterance(text);
      utterance.lang = 'fa-IR';
      utterance.onend = () => {
        if (requestId === speechRequestIdRef.current) setSpeaking(false);
      };
      utterance.onerror = () => {
        if (requestId === speechRequestIdRef.current) setSpeaking(false);
      };
      setSpeaking(true);
      synth.speak(utterance);
      return true;
    } catch {
      return false;
    }
  };

  const handleSpeech = async (text: string) => {
    if (!text.trim()) return;
    stopAudio();
    const requestId = speechRequestIdRef.current;
    setSpeaking(true);
    setError('');
    try {
      const blob = await assistantService.speech(text);
      if (requestId !== speechRequestIdRef.current) return;
      const url = URL.createObjectURL(blob);
      audioUrlRef.current = url;
      const audio = new Audio(url);
      audioRef.current = audio;
      audio.onended = () => {
        if (requestId !== speechRequestIdRef.current) return;
        if (audioRef.current === audio) audioRef.current = null;
        if (audioUrlRef.current === url) audioUrlRef.current = null;
        URL.revokeObjectURL(url);
        setSpeaking(false);
      };
      audio.onerror = () => {
        if (requestId !== speechRequestIdRef.current) return;
        if (audioRef.current === audio) audioRef.current = null;
        if (audioUrlRef.current === url) audioUrlRef.current = null;
        URL.revokeObjectURL(url);
        setSpeaking(false);
        stopAudio();
        if (speakWithBrowser(text)) return;
        setError('خطا در پخش گفتار. سرویس تبدیل متن به گفتار ممکن است در دسترس نباشد.');
      };
      await audio.play();
    } catch (err: unknown) {
      if (requestId !== speechRequestIdRef.current) return;
      stopAudio();
      if (speakWithBrowser(text)) return;
      setSpeaking(false);
      setError(extractErrorMessage(err, 'خطا در پخش گفتار. سرویس تبدیل متن به گفتار ممکن است در دسترس نباشد.'));
    }
  };

  const speakReply = (assistantReply: AssistantReply) => {
    lastReplyRef.current = assistantReply;
    if (assistantReply.message) void handleSpeech(assistantReply.message);
  };

  const sendMessage = async (rawText: string) => {
    const content = rawText.trim();
    if (!content || loadingRef.current) return;
    loadingRef.current = true;
    const userMsg: AssistantTurn = { role: 'user', content };
    const next = [...messagesRef.current, userMsg];
    messagesRef.current = next;
    setMessages(next);
    setInput('');
    setVoiceStatus('');
    setLoading(true);
    setError('');
    setSuccess('');
    try {
      const assistantReply = await assistantService.chat(next);
      if (assistantReply.mode) {
        setGeminiFallback(assistantReply.mode === 'FALLBACK');
      }
      const assistantMsg: AssistantTurn = { role: 'assistant', content: assistantReply.message };
      const updated = [...messagesRef.current, assistantMsg];
      messagesRef.current = updated;
      setMessages(updated);
      setReply(assistantReply);
      speakReply(assistantReply);
    } catch (err: unknown) {
      if (mountedRef.current) {
        setError(extractErrorMessage(err, 'خطا در ارتباط با دستیار.'));
      }
    } finally {
      loadingRef.current = false;
      if (mountedRef.current) setLoading(false);
    }
  };

  const handleSend = () => {
    if (listening || recording) return;
    void sendMessage(input);
  };

  const startListening = () => {
    if (interactionMode === 'TEXT_ONLY') return;
    if (recognitionRef.current || loadingRef.current) return;
    setError('');
    setSuccess('');
    const SpeechRecognitionCtor = getSpeechRecognitionCtor();
    if (!SpeechRecognitionCtor) {
      setBrowserSttFailed(true);
      setVoiceStatus('تشخیص گفتار مرورگر پشتیبانی نمی‌شود؛ از ضبط صدا و ارسال به سرور استفاده کنید.');
      return;
    }
    const recognition = new SpeechRecognitionCtor();
    recognition.lang = 'fa-IR';
    recognition.continuous = false;
    recognition.interimResults = true;
    let finalText = '';
    let interimText = '';
    let errorHandled = false;
    recognition.onresult = (event) => {
      interimText = '';
      for (let i = event.resultIndex; i < event.results.length; i += 1) {
        const result = event.results[i];
        const text = result[0]?.transcript ?? '';
        if (result.isFinal) finalText += text;
        else interimText += text;
      }
      const spoken = (finalText + interimText).trim();
      if (spoken) {
        setInput(spoken);
        setVoiceStatus('در حال شنیدن...');
      }
    };
    recognition.onerror = (event) => {
      if (event.error === 'aborted') return;
      errorHandled = true;
      setListening(false);
      if (event.error === 'no-speech') {
        setVoiceStatus('صدایی شنیده نشد. دوباره تلاش کنید.');
        return;
      }
      setBrowserSttFailed(true);
      if (event.error === 'not-allowed' || event.error === 'service-not-allowed') {
        setError('دسترسی به میکروفن داده نشد. لطفاً اجازه دسترسی را فعال کنید یا متن را تایپ کنید.');
        return;
      }
      setVoiceStatus('تشخیص گفتار مرورگر انجام نشد؛ می‌توانید ضبط صدا را به سرور بفرستید.');
    };
    recognition.onend = () => {
      recognitionRef.current = null;
      setListening(false);
      if (errorHandled) return;
      const transcript = (finalText + interimText).trim();
      if (transcript) {
        setVoiceStatus('در حال ارسال متن تشخیص‌داده‌شده...');
        void sendMessage(transcript);
      } else {
        setVoiceStatus('');
      }
    };
    recognitionRef.current = recognition;
    try {
      recognition.start();
      setListening(true);
      setVoiceStatus('در حال شنیدن... بگویید.');
    } catch {
      recognitionRef.current = null;
      setListening(false);
      setBrowserSttFailed(true);
      setError('شروع تشخیص گفتار مرورگر ممکن نشد؛ از ضبط صدا استفاده کنید.');
    }
  };

  const stopListening = () => {
    try {
      recognitionRef.current?.stop();
    } catch {
      // Recognition already ended.
    }
  };

  const startRecording = async () => {
    if (interactionMode === 'TEXT_ONLY') return;
    if (startingRecordingRef.current || recorderRef.current || loadingRef.current) return;
    setError('');
    setSuccess('');
    if (
      typeof navigator === 'undefined' ||
      !navigator.mediaDevices?.getUserMedia ||
      typeof MediaRecorder === 'undefined'
    ) {
      setError('ضبط صدا در این مرورگر پشتیبانی نمی‌شود. لطفاً متن را تایپ کنید.');
      return;
    }
    startingRecordingRef.current = true;
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      if (!mountedRef.current) {
        stream.getTracks().forEach((track) => track.stop());
        return;
      }
      streamRef.current = stream;
      chunksRef.current = [];
      const recorder = new MediaRecorder(stream);
      recorderRef.current = recorder;
      recorder.ondataavailable = (event) => {
        if (event.data && event.data.size > 0) chunksRef.current.push(event.data);
      };
      recorder.onstop = async () => {
        const type = recorder.mimeType || chunksRef.current[0]?.type || 'audio/webm';
        const recorded = new Blob(chunksRef.current, { type });
        stream.getTracks().forEach((track) => track.stop());
        streamRef.current = null;
        recorderRef.current = null;
        setRecording(false);
        if (recorded.size === 0) {
          setVoiceStatus('صدایی ضبط نشد. دوباره تلاش کنید.');
          return;
        }
        setVoiceStatus('در حال تبدیل و ارسال صدا به سرور...');
        try {
          const wav = await toWavBlob(recorded);
          const result = await assistantService.transcribe(wav);
          if (!mountedRef.current) return;
          const transcript = result.transcript?.trim();
          if (!transcript) {
            setVoiceStatus('');
            setError('متنی از صدا تشخیص داده نشد. دوباره تلاش کنید یا متن را تایپ کنید.');
            return;
          }
          setInput(transcript);
          setVoiceStatus('');
          void sendMessage(transcript);
        } catch (err: unknown) {
          setVoiceStatus('');
          setError(extractErrorMessage(err, 'خطا در تبدیل گفتار به متن. لطفاً متن را تایپ کنید.'));
        }
      };
      recorder.start();
      setRecording(true);
      setVoiceStatus('در حال ضبط صدا... برای پایان دوباره دکمه را بزنید.');
    } catch {
      setRecording(false);
      setError('دسترسی به میکروفن ممکن نشد. لطفاً اجازه دسترسی را بدهید یا متن را تایپ کنید.');
    } finally {
      startingRecordingRef.current = false;
    }
  };

  const stopRecording = () => {
    const recorder = recorderRef.current;
    if (recorder && recorder.state !== 'inactive') {
      recorder.stop();
    }
  };

  const toggleMic = () => {
    if (interactionMode === 'TEXT_ONLY' || loadingRef.current || confirmingOption !== null) return;
    if (listening) {
      stopListening();
      return;
    }
    if (recording) {
      stopRecording();
      return;
    }
    startListening();
  };

  const toggleServerRecording = () => {
    if (interactionMode === 'TEXT_ONLY' || loadingRef.current || confirmingOption !== null) return;
    if (recording) {
      stopRecording();
      return;
    }
    if (listening) stopListening();
    void startRecording();
  };

  const handleChooseOption = async (option: AssistantOption) => {
    const proposal = reply?.proposal;
    if (!proposal || confirmingRef.current) return;
    confirmingRef.current = true;
    setConfirmingOption(option.slotId);
    setError('');
    setSuccess('');
    try {
      await appointmentProposalService.updateBookingProposal(proposal.id, {
        doctorId: option.doctorId,
        slotId: option.slotId,
        sessionType: option.sessionType === 'BOTH' ? undefined : option.sessionType
      });
      if (option.sessionType === 'BOTH') {
        await appointmentProposalService.updateBookingProposal(proposal.id, {
          sessionType: 'VIRTUAL'
        });
      }
      await appointmentProposalService.confirmBookingProposal(proposal.id);
      setSuccess('نوبت شما با موفقیت ثبت شد.');
      setReply(null);
      onNavigate?.('my-schedule');
    } catch (err: unknown) {
      setError(extractErrorMessage(err, 'خطا در ثبت نوبت. ممکن است این زمان قبلاً رزرو شده باشد.'));
    } finally {
      confirmingRef.current = false;
      setConfirmingOption(null);
    }
  };

  return (
    <Box data-mode={interactionMode}>
      <Stack spacing={2}>
        <Box>
          <Typography variant="h4" sx={{ fontWeight: 800 }}>دستیار هوشمند نوبت‌دهی</Typography>
          <Typography variant="body2" color="text.secondary">
            علائم یا نیاز خود را بنویسید؛ دستیار بهترین پزشکان و نوبت را پیشنهاد می‌دهد.
          </Typography>
        </Box>

        {interactionMode === 'VOICE_FALLBACK' && (
          <Alert severity="info" data-testid="fallback-mode-notice">
            دستیار در حالت پشتیبان است و مکالمه بدون سرویس هوش مصنوعی ادامه پیدا می‌کند.
          </Alert>
        )}
        {interactionMode === 'TEXT_ONLY' && (
          <Alert severity="warning" data-testid="voice-unavailable-notice">
            ورود صوتی موقتاً در دسترس نیست. لطفاً پیام خود را تایپ کنید.
          </Alert>
        )}
        {error && <Alert severity="error" onClose={() => setError('')}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess('')}>{success}</Alert>}

        <Card>
          <CardContent>
            <Stack spacing={1} sx={{ minHeight: 200, maxHeight: 400, overflow: 'auto', mb: 2 }}>
              {messages.length === 0 && (
                <Typography variant="body2" color="text.secondary">
                  مثلاً بنویسید: «از دیشب سردرد شدید دارم و یک نوبت می‌خواهم».
                </Typography>
              )}
              {messages.map((m, i) => (
                <Box
                  key={i}
                  sx={{
                    alignSelf: m.role === 'user' ? 'flex-end' : 'flex-start',
                    maxWidth: '80%',
                    bgcolor: m.role === 'user' ? 'primary.main' : 'action.hover',
                    color: m.role === 'user' ? 'primary.contrastText' : 'text.primary',
                    borderRadius: 2,
                    px: 1.5,
                    py: 1
                  }}
                >
                  <Typography variant="body2">{m.content}</Typography>
                </Box>
              ))}
              {loading && <CircularProgress size={20} sx={{ alignSelf: 'flex-start', mt: 1 }} aria-label="در حال پاسخ‌دهی" />}
              {reply?.state === 'EMERGENCY' && (
                <Alert severity="error" sx={{ mb: 2 }}>
                  {reply.message}
                </Alert>
              )}
              {reply?.state === 'PROPOSAL' && reply.options && reply.options.length > 0 && (
                <Stack spacing={1} sx={{ mb: 2 }}>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                    گزینه‌های پیشنهادی (انتخاب کنید تا نوبت ثبت شود):
                  </Typography>
                  {reply.options.map((option) => (
                    <Box
                      key={`${option.doctorId}-${option.slotId}`}
                      sx={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'center',
                        flexWrap: 'wrap',
                        gap: 1,
                        border: '1px solid',
                        borderColor: 'divider',
                        borderRadius: 1,
                        p: 1
                      }}
                    >
                      <Box>
                        <Typography variant="body2" sx={{ fontWeight: 700 }}>
                          {option.doctorName}
                          {option.specialtyName ? ` — ${option.specialtyName}` : ''}
                        </Typography>
                        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mt: 0.5 }}>
                          <Chip size="small" label={SESSION_TYPE_LABEL[option.sessionType] || option.sessionType} />
                          <Typography variant="caption" color="text.secondary">
                            {option.whenText || formatDateTime(option.startAt)}
                          </Typography>
                        </Stack>
                      </Box>
                      <Button
                        variant="contained"
                        size="small"
                        disabled={confirmingOption !== null}
                        onClick={() => handleChooseOption(option)}
                      >
                        {confirmingOption === option.slotId ? 'در حال ثبت...' : 'تأیید این نوبت'}
                      </Button>
                    </Box>
                  ))}
                </Stack>
              )}
              {reply?.state === 'NO_AVAILABILITY' && (
                <Alert severity="warning" sx={{ mb: 2 }}>
                  {reply.message}
                </Alert>
              )}

              <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
                <TextField
                  size="small"
                  placeholder="پیام خود را بنویسید..."
                  value={input}
                  onChange={(e) => setInput(e.target.value)}
                  onKeyDown={(e) => { if (e.key === 'Enter') handleSend(); }}
                  disabled={loading}
                  sx={{ flex: '1 1 220px', minWidth: 0 }}
                />
                <Button
                  variant="contained"
                  onClick={handleSend}
                  disabled={loading || listening || recording || !input.trim()}
                >
                  ارسال
                </Button>
                <Button
                  variant="outlined"
                  onClick={() => {
                    if (lastReplyRef.current?.message) void handleSpeech(lastReplyRef.current.message);
                  }}
                  disabled={loading || speaking || !lastReplyRef.current?.message}
                >
                  {speaking ? 'در حال پخش...' : 'پخش صدا'}
                </Button>
                <Button
                  variant="outlined"
                  color={listening ? 'error' : 'primary'}
                  onClick={toggleMic}
                  disabled={loading || recording || confirmingOption !== null || interactionMode === 'TEXT_ONLY'}
                  aria-label={listening ? 'پایان ضبط صدا با میکروفن' : 'ضبط صدا با میکروفن'}
                >
                  {listening ? 'پایان ضبط' : '🎤 گفتن با صدا'}
                </Button>
                {interactionMode !== 'TEXT_ONLY' && (!speechRecognitionSupported || browserSttFailed || recording) && (
                  <Button
                    variant="outlined"
                    color={recording ? 'error' : 'secondary'}
                    onClick={toggleServerRecording}
                    disabled={loading || listening || confirmingOption !== null}
                  >
                    {recording ? 'پایان ضبط صدا' : 'ضبط صدا و ارسال به سرور'}
                  </Button>
                )}
              </Stack>
              {voiceStatus && (
                <Typography variant="caption" color="text.secondary" role="status">
                  {voiceStatus}
                </Typography>
              )}
            </Stack>
          </CardContent>
        </Card>
      </Stack>
    </Box>
  );
}
