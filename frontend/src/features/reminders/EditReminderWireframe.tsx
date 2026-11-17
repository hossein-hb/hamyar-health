import React, { useState, useEffect } from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton
} from '../../components/common';
import ReminderForm from './ReminderForm';
import { reminderService } from '../../services/reminderService';
import { Reminder, ReminderFormData } from '../../types/reminder';

interface EditReminderWireframeProps {
  onNavigate: (screenId: string) => void;
  reminderId?: string | null;
}

export default function EditReminderWireframe({
  onNavigate,
  reminderId
}: EditReminderWireframeProps) {
  const [reminder, setReminder] = useState<Reminder | null>(null);
  const [notFound, setNotFound] = useState<boolean>(false);

  useEffect(() => {
    let item: Reminder | undefined;
    if (reminderId) {
      item = reminderService.getById(reminderId);
    }

    if (!item) {
      // Fallback to first available reminder if none found or no ID provided
      const all = reminderService.getAll();
      item = all.length > 0 ? all[0] : undefined;
    }

    if (item) {
      setReminder(item);
      setNotFound(false);
    } else {
      setNotFound(true);
    }
  }, [reminderId]);

  const handleSave = (data: ReminderFormData) => {
    if (!reminder) return;
    reminderService.update(reminder.id, data);
    setTimeout(() => {
      onNavigate('reminders-list');
    }, 400);
  };

  if (notFound || !reminder) {
    return (
      <div className="wf-reminder-edit" aria-label="ویرایش یادآور">
        <WireframePageTitle
          title="ویرایش یادآور"
          subtitle="یادآور مورد نظر یافت نشد"
          action={
            <WireframeButton variant="outline" onClick={() => onNavigate('reminders-list')}>
              بازگشت به لیست یادآورها
            </WireframeButton>
          }
        />
        <WireframeCard style={{ textAlign: 'center', padding: '40px 20px' }}>
          <div style={{ fontSize: '2.5rem', marginBottom: '12px' }} aria-hidden="true">
            [✕]
          </div>
          <h3 style={{ fontSize: 'var(--font-size-lg)', fontWeight: '800', marginBottom: '8px' }}>
            یادآور مورد نظر یافت نشد
          </h3>
          <p style={{ color: 'var(--color-text-muted)', marginBottom: '20px' }}>
            ممکن است این یادآور قبلاً حذف شده باشد یا شناسه آن نامعتبر باشد.
          </p>
          <WireframeButton variant="primary" size="lg" onClick={() => onNavigate('reminders-list')}>
            بازگشت به لیست یادآورها
          </WireframeButton>
        </WireframeCard>
      </div>
    );
  }

  return (
    <div className="wf-reminder-edit" aria-label="ویرایش یادآور">
      <WireframePageTitle
        title="ویرایش یادآور دارویی / مراقبتی"
        subtitle={`شناسه یادآور: ${reminder.id} — ویرایش مقادیر ثبت‌شده`}
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>داشبورد همیار</a> »{' '}
            <a onClick={() => onNavigate('reminders-list')}>لیست یادآورها</a> » ویرایش {reminder.id}
          </span>
        }
        action={
          <div style={{ display: 'flex', gap: '8px' }}>
            <WireframeButton variant="outline" onClick={() => onNavigate('reminders-list')}>
              لیست یادآورها
            </WireframeButton>
            <WireframeButton variant="outline" onClick={() => onNavigate('patient-dashboard')}>
              انصراف
            </WireframeButton>
          </div>
        }
      />

      <ReminderForm
        mode="edit"
        initialData={reminder}
        onSave={handleSave}
        onCancel={() => onNavigate('reminders-list')}
      />
    </div>
  );
}
