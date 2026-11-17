import React from 'react';
import {
  WireframePageTitle,
  WireframeButton
} from '../../components/common';
import ReminderForm from './ReminderForm';
import { reminderService } from '../../services/reminderService';
import { ReminderFormData } from '../../types/reminder';

interface CreateReminderWireframeProps {
  onNavigate: (screenId: string) => void;
}

export default function CreateReminderWireframe({ onNavigate }: CreateReminderWireframeProps) {
  const handleSave = (data: ReminderFormData) => {
    reminderService.create(data);
    setTimeout(() => {
      onNavigate('reminders-list');
    }, 400);
  };

  return (
    <div className="wf-reminder-create" aria-label="ایجاد یادآور جدید">
      <WireframePageTitle
        title="ایجاد یادآور جدید"
        subtitle="فرم ثبت یادآوری داروها، پایش سلامت، معاینات و فعالیت‌های درمانی روزانه"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>داشبورد همیار</a> »{' '}
            <a onClick={() => onNavigate('reminders-list')}>لیست یادآورها</a> » یادآور جدید
          </span>
        }
        action={
          <div style={{ display: 'flex', gap: '8px' }}>
            <WireframeButton variant="outline" onClick={() => onNavigate('reminders-list')}>
              مشاهده لیست یادآورها
            </WireframeButton>
            <WireframeButton variant="outline" onClick={() => onNavigate('patient-dashboard')}>
              انصراف و بازگشت
            </WireframeButton>
          </div>
        }
      />

      <ReminderForm
        mode="create"
        onSave={handleSave}
        onCancel={() => onNavigate('patient-dashboard')}
        onNavigateDraft={() => onNavigate('reminder-draft-confirm')}
      />
    </div>
  );
}
