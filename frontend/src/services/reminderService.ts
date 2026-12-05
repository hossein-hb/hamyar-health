import { apiRequest } from './apiClient';
import { Reminder, ReminderFormData } from '../types/reminder';

const STORAGE_KEY = 'hamyar_reminders_v1';
const TODAY_DATE = '1402/12/14';

const INITIAL_REMINDERS: Reminder[] = [
  {
    id: 'REM-101',
    title: 'قرص متفورمین ۵۰۰ میلی‌گرم',
    description: 'همراه با صبحانه و یک لیوان آب کامل مصرف شود.',
    date: TODAY_DATE,
    time: '08:30',
    repetition: 'روزانه',
    isActive: true,
    category: 'دارو',
    isCompleted: true,
    alertType: 'صوتی و اعلان گوشی',
    notifyContact: true,
    createdAt: '1402/12/01'
  },
  {
    id: 'REM-102',
    title: 'قرص لوزارتان ۲۵ (فشار خون)',
    description: 'بعد از صرف ناهار میل شود. در صورت احساس سرگیجه استراحت کنید.',
    date: TODAY_DATE,
    time: '13:15',
    repetition: 'روزانه',
    isActive: true,
    category: 'دارو',
    isCompleted: false,
    alertType: 'پیامک صوتی خودکار',
    notifyContact: true,
    createdAt: '1402/12/01'
  },
  {
    id: 'REM-103',
    title: 'اندازه‌گیری و ثبت قند خون',
    description: 'ثبت در سامانه پیش از صرف وعده عصرانه.',
    date: TODAY_DATE,
    time: '17:00',
    repetition: 'روزانه',
    isActive: true,
    category: 'پایش سلامت',
    isCompleted: false,
    alertType: 'صوتی و اعلان گوشی',
    notifyContact: false,
    createdAt: '1402/12/05'
  },
  {
    id: 'REM-104',
    title: 'قطره چشمی اشک مصنوعی',
    description: 'دو قطره در چشم راست پیش از خواب.',
    date: TODAY_DATE,
    time: '21:00',
    repetition: 'روزانه',
    isActive: true,
    category: 'دارو',
    isCompleted: false,
    alertType: 'صوتی و اعلان گوشی',
    notifyContact: false,
    createdAt: '1402/12/08'
  },
  {
    id: 'REM-105',
    title: 'شربت دیفن‌هیدرامین',
    description: 'دوره درمان سرماخوردگی پایان یافته و غیرفعال است.',
    date: '1402/12/10',
    time: '22:30',
    repetition: 'بدون تکرار',
    isActive: false,
    category: 'دارو',
    isCompleted: false,
    alertType: 'پیامک متنی',
    notifyContact: false,
    createdAt: '1402/12/05'
  },
  {
    id: 'REM-106',
    title: 'آزمایش خون دوره‌ای ناشتا',
    description: 'مراجعه به آزمایشگاه مرکزی با حداقل ۸ ساعت ناشتایی کامل.',
    date: '1402/12/20',
    time: '07:30',
    repetition: 'ماهانه',
    isActive: true,
    category: 'معاینه',
    isCompleted: false,
    alertType: 'پیامک متنی',
    notifyContact: true,
    createdAt: '1402/12/10'
  }
];

type Listener = () => void;

class ReminderService {
  private reminders: Reminder[] = [];
  private listeners: Set<Listener> = new Set();
  private initialized = false;

  constructor() {
    this.init();
  }

  private init(): void {
    if (this.initialized) return;
    try {
      const stored = localStorage.getItem(STORAGE_KEY);
      if (stored) {
        const parsed = JSON.parse(stored);
        if (Array.isArray(parsed) && parsed.length > 0) {
          this.reminders = parsed;
          this.initialized = true;
          return;
        }
      }
    } catch {
      // Fallback to initial reminders if localStorage is unavailable or corrupted
    }
    this.reminders = [...INITIAL_REMINDERS];
    this.saveToStorage();
    this.initialized = true;
  }

  private saveToStorage(): void {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(this.reminders));
    } catch {
      // Ignore storage errors in restricted environments
    }
    this.notify();
  }

  private notify(): void {
    this.listeners.forEach((listener) => {
      try {
        listener();
      } catch (err) {
        console.error('Error in reminder listener:', err);
      }
    });
  }

  public subscribe(listener: Listener): () => void {
    this.listeners.add(listener);
    return () => {
      this.listeners.delete(listener);
    };
  }

  public getTodayDate(): string {
    return TODAY_DATE;
  }

  public getAll(): Reminder[] {
    return [...this.reminders];
  }

  public getToday(): Reminder[] {
    return this.reminders.filter(
      (r) => r.isActive && (r.date === TODAY_DATE || r.repetition === 'روزانه' || r.repetition === 'هر ۱۲ ساعت' || r.repetition === 'هر ۸ ساعت')
    );
  }

  public getById(id: string): Reminder | undefined {
    return this.reminders.find((r) => r.id === id);
  }

  public create(data: ReminderFormData): Reminder {
    const nextNum = Math.floor(100 + Math.random() * 900);
    const newReminder: Reminder = {
      ...data,
      id: `REM-${nextNum}`,
      createdAt: TODAY_DATE,
      isCompleted: false
    };

    // Add to beginning of list
    this.reminders = [newReminder, ...this.reminders];
    this.saveToStorage();
    return newReminder;
  }

  public update(id: string, updates: Partial<ReminderFormData>): Reminder {
    const idx = this.reminders.findIndex((r) => r.id === id);
    if (idx === -1) {
      throw new Error(`یادآور با شناسه ${id} یافت نشد.`);
    }

    const updated: Reminder = {
      ...this.reminders[idx],
      ...updates
    };

    this.reminders = [
      ...this.reminders.slice(0, idx),
      updated,
      ...this.reminders.slice(idx + 1)
    ];

    this.saveToStorage();
    return updated;
  }

  public delete(id: string): boolean {
    const initialLen = this.reminders.length;
    this.reminders = this.reminders.filter((r) => r.id !== id);
    const deleted = this.reminders.length < initialLen;
    if (deleted) {
      this.saveToStorage();
    }
    return deleted;
  }

  public toggleStatus(id: string): Reminder {
    const item = this.getById(id);
    if (!item) {
      throw new Error(`یادآور با شناسه ${id} یافت نشد.`);
    }
    return this.update(id, { isActive: !item.isActive });
  }

  public toggleCompletion(id: string): Reminder {
    const item = this.getById(id);
    if (!item) {
      throw new Error(`یادآور با شناسه ${id} یافت نشد.`);
    }
    const idx = this.reminders.findIndex((r) => r.id === id);
    const updated: Reminder = {
      ...item,
      isCompleted: !item.isCompleted
    };
    this.reminders = [
      ...this.reminders.slice(0, idx),
      updated,
      ...this.reminders.slice(idx + 1)
    ];
    this.saveToStorage();
    return updated;
  }

  public resetToDefaults(): void {
    this.reminders = [...INITIAL_REMINDERS];
    this.saveToStorage();
  }

  // OpenAPI-connected async methods
  public async fetchAll(params: { page?: number; size?: number } = {}): Promise<unknown> {
    const query = new URLSearchParams();
    if (params.page !== undefined) query.set('page', String(params.page));
    if (params.size !== undefined) query.set('size', String(params.size));
    const qs = query.toString();
    return apiRequest<unknown>(`/reminders${qs ? `?${qs}` : ''}`);
  }

  public async fetchToday(): Promise<unknown[]> {
    return apiRequest<unknown[]>('/reminders/today');
  }

  public async fetchById(id: number | string): Promise<unknown> {
    return apiRequest<unknown>(`/reminders/${id}`);
  }

  public async createAsync(payload: {
    title: string;
    description?: string;
    remindAt: string;
    type: 'APPOINTMENT' | 'PREPARATION' | string;
  }): Promise<unknown> {
    return apiRequest<unknown>('/reminders', { method: 'POST', body: payload });
  }

  public async updateAsync(
    id: number | string,
    payload: { title?: string; description?: string; remindAt?: string; type?: string }
  ): Promise<unknown> {
    return apiRequest<unknown>(`/reminders/${id}`, { method: 'PUT', body: payload });
  }

  public async deleteAsync(id: number | string): Promise<void> {
    return apiRequest<void>(`/reminders/${id}`, { method: 'DELETE' });
  }

  public async completeAsync(id: number | string): Promise<unknown> {
    return apiRequest<unknown>(`/reminders/${id}/complete`, { method: 'PATCH' });
  }

  public async dismissAsync(id: number | string): Promise<unknown> {
    return apiRequest<unknown>(`/reminders/${id}/dismiss`, { method: 'PATCH' });
  }

  public async snoozeAsync(id: number | string, minutes: number): Promise<unknown> {
    return apiRequest<unknown>(`/reminders/${id}/snooze`, {
      method: 'PATCH',
      body: { minutes }
    });
  }
}

export const reminderService = new ReminderService();
