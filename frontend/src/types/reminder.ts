export type RepetitionSchedule =
  | 'بدون تکرار'
  | 'روزانه'
  | 'هر ۱۲ ساعت'
  | 'هر ۸ ساعت'
  | 'هفتگی'
  | 'ماهانه';

export type ReminderCategory = 'دارو' | 'پایش سلامت' | 'معاینه' | 'سایر';

export interface Reminder {
  id: string;
  title: string;
  description?: string;
  date: string; // Persian date string, e.g. '1402/12/14'
  time: string; // 24h format, e.g. '08:30'
  repetition: RepetitionSchedule;
  isActive: boolean;
  category?: ReminderCategory;
  isCompleted?: boolean;
  notifyContact?: boolean;
  alertType?: string;
  createdAt?: string;
}

export type ReminderFormData = Omit<Reminder, 'id' | 'createdAt'>;

export type ReminderFilter = 'all' | 'active' | 'inactive';

export interface DailyScheduleItem {
  id: string;
  time: string;
  title: string;
  type: 'reminder' | 'appointment' | 'activity';
  status: string;
  isCompleted: boolean;
  description?: string;
  reminderId?: string;
}
