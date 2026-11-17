import React, { useState, useEffect } from 'react';
import {
  WireframePageTitle,
  WireframeCard,
  WireframeButton,
  WireframeSection
} from '../../components/common';
import { reminderService } from '../../services/reminderService';
import { Reminder, ReminderFilter } from '../../types/reminder';

interface RemindersListPageProps {
  onNavigate: (screenId: string, params?: { reminderId?: string }) => void;
}

export default function RemindersListPage({ onNavigate }: RemindersListPageProps) {
  const [reminders, setReminders] = useState<Reminder[]>([]);
  const [filter, setFilter] = useState<ReminderFilter>('all');
  const [reminderToDelete, setReminderToDelete] = useState<Reminder | null>(null);
  const [notification, setNotification] = useState<{ type: 'success' | 'error'; message: string } | null>(null);

  const loadReminders = () => {
    try {
      const all = reminderService.getAll();
      setReminders(all);
    } catch {
      setNotification({
        type: 'error',
        message: 'خطا در بارگذاری لیست یادآورها. لطفاً صفحه را تازه‌سازی نمایید.'
      });
    }
  };

  useEffect(() => {
    loadReminders();
    const unsubscribe = reminderService.subscribe(() => {
      loadReminders();
    });
    return () => unsubscribe();
  }, []);

  // Filter reminders
  const filteredReminders = reminders.filter((r) => {
    if (filter === 'active') return r.isActive;
    if (filter === 'inactive') return !r.isActive;
    return true;
  });

  const activeCount = reminders.filter((r) => r.isActive).length;
  const inactiveCount = reminders.length - activeCount;

  // Toggle active/inactive status
  const handleToggleStatus = (id: string, title: string) => {
    try {
      const updated = reminderService.toggleStatus(id);
      setNotification({
        type: 'success',
        message: `وضعیت یادآور «${title}» به ${updated.isActive ? 'فعال [✓]' : 'غیرفعال [⊘]'} تغییر یافت.`
      });
    } catch {
      setNotification({
        type: 'error',
        message: 'خطا در تغییر وضعیت یادآور.'
      });
    }
  };

  // Confirm delete
  const handleDeleteConfirm = () => {
    if (!reminderToDelete) return;
    const title = reminderToDelete.title;
    try {
      const success = reminderService.delete(reminderToDelete.id);
      if (success) {
        setNotification({
          type: 'success',
          message: `یادآور «${title}» با موفقیت حذف گردید.`
        });
      } else {
        setNotification({
          type: 'error',
          message: 'حذف یادآور با خطا مواجه شد.'
        });
      }
    } catch {
      setNotification({
        type: 'error',
        message: 'عملیات حذف یادآور ناموفق بود.'
      });
    } finally {
      setReminderToDelete(null);
    }
  };

  return (
    <div className="wf-reminders-list" aria-label="مدیریت و لیست یادآورها">
      {/* Page Title & Top Actions */}
      <WireframePageTitle
        title="لیست کامل یادآورها"
        subtitle="مشاهده، فیلتر، ویرایش و مدیریت یادآورهای دارویی و مراقبتی بیمار"
        breadcrumbs={
          <span>
            <a onClick={() => onNavigate('patient-dashboard')}>داشبورد همیار</a> » لیست یادآورها
          </span>
        }
        action={
          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
            <WireframeButton
              variant="primary"
              size="lg"
              style={{ minHeight: '48px', fontWeight: '800' }}
              onClick={() => onNavigate('reminder-create')}
              ariaLabel="ایجاد و ثبت یادآور جدید"
            >
              + ثبت یادآور جدید
            </WireframeButton>
            <WireframeButton
              variant="outline"
              onClick={() => onNavigate('patient-dashboard')}
              ariaLabel="بازگشت به داشبورد اصلی"
            >
              بازگشت به خانه
            </WireframeButton>
          </div>
        }
      />

      {/* Success or Error Feedback Banner */}
      {notification && (
        <div
          role={notification.type === 'error' ? 'alert' : 'status'}
          aria-live="polite"
          style={{
            backgroundColor: notification.type === 'error' ? '#fef2f2' : '#f0fdf4',
            border: notification.type === 'error' ? '2px solid #991b1b' : '2px solid #166534',
            color: notification.type === 'error' ? '#7f1d1d' : '#14532d',
            padding: '14px 18px',
            borderRadius: 'var(--border-radius)',
            marginBottom: 'var(--spacing-lg)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            fontWeight: 'bold',
            gap: '12px'
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <span aria-hidden="true">{notification.type === 'error' ? '[✕]' : '[✓]'}</span>
            <span>{notification.message}</span>
          </div>
          <button
            type="button"
            onClick={() => setNotification(null)}
            style={{
              background: 'none',
              border: 'none',
              fontWeight: 'bold',
              cursor: 'pointer',
              fontSize: '1.1rem',
              color: 'inherit'
            }}
            aria-label="بستن این پیام"
          >
            ×
          </button>
        </div>
      )}

      {/* Delete Confirmation Modal / Accessible Overlay */}
      {reminderToDelete && (
        <div
          role="dialog"
          aria-modal="true"
          aria-labelledby="delete-dialog-title"
          aria-describedby="delete-dialog-desc"
          style={{
            position: 'fixed',
            top: 0,
            left: 0,
            right: 0,
            bottom: 0,
            backgroundColor: 'rgba(0, 0, 0, 0.65)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            zIndex: 9999,
            padding: '20px'
          }}
        >
          <div
            style={{
              backgroundColor: '#ffffff',
              border: '3px solid #18181b',
              borderRadius: 'var(--border-radius)',
              maxWidth: '520px',
              width: '100%',
              padding: '24px',
              boxShadow: '0 8px 30px rgba(0,0,0,0.3)'
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: '10px', marginBottom: '14px' }}>
              <span style={{ fontSize: '1.8rem' }} aria-hidden="true">[⚠️]</span>
              <h3 id="delete-dialog-title" style={{ fontSize: 'var(--font-size-xl)', fontWeight: '800', margin: 0 }}>
                تأیید حذف یادآور
              </h3>
            </div>

            <p id="delete-dialog-desc" style={{ fontSize: 'var(--font-size-base)', lineHeight: '1.6', marginBottom: '20px' }}>
              آیا از حذف یادآور <strong>«{reminderToDelete.title}»</strong> اطمینان دارید؟
              <br />
              این اقدام غیرقابل بازگشت است و اعلان‌های این یادآور برای همیشه متوقف خواهد شد.
            </p>

            <div style={{ display: 'flex', gap: '12px', justifyContent: 'flex-start', flexWrap: 'wrap' }}>
              <WireframeButton
                variant="primary"
                size="lg"
                style={{
                  backgroundColor: '#991b1b',
                  borderColor: '#7f1d1d',
                  color: '#ffffff',
                  minHeight: '48px',
                  fontWeight: '800'
                }}
                onClick={handleDeleteConfirm}
                ariaLabel={`تأیید حذف دائمی یادآور ${reminderToDelete.title}`}
              >
                بله، یادآور حذف شود
              </WireframeButton>
              <WireframeButton
                variant="outline"
                size="lg"
                style={{ minHeight: '48px' }}
                onClick={() => setReminderToDelete(null)}
                ariaLabel="انصراف از حذف یادآور"
              >
                انصراف و لغو
              </WireframeButton>
            </div>
          </div>
        </div>
      )}

      {/* Filter Tabs */}
      <WireframeSection title="فیلتر و دسته‌بندی یادآورها">
        <div
          role="tablist"
          aria-label="فیلترهای لیست یادآورها"
          style={{
            display: 'flex',
            gap: '8px',
            borderBottom: '2px solid var(--color-border)',
            paddingBottom: '8px',
            flexWrap: 'wrap'
          }}
        >
          <button
            type="button"
            role="tab"
            aria-selected={filter === 'all'}
            onClick={() => setFilter('all')}
            style={{
              padding: '10px 18px',
              minHeight: '48px',
              border: filter === 'all' ? '2px solid #18181b' : '1px solid var(--color-border)',
              backgroundColor: filter === 'all' ? '#18181b' : '#ffffff',
              color: filter === 'all' ? '#ffffff' : 'inherit',
              fontWeight: filter === 'all' ? '800' : 'normal',
              borderRadius: 'var(--border-radius)',
              cursor: 'pointer',
              fontSize: 'var(--font-size-base)'
            }}
          >
            همه یادآورها ({reminders.length})
          </button>

          <button
            type="button"
            role="tab"
            aria-selected={filter === 'active'}
            onClick={() => setFilter('active')}
            style={{
              padding: '10px 18px',
              minHeight: '48px',
              border: filter === 'active' ? '2px solid #18181b' : '1px solid var(--color-border)',
              backgroundColor: filter === 'active' ? '#18181b' : '#ffffff',
              color: filter === 'active' ? '#ffffff' : 'inherit',
              fontWeight: filter === 'active' ? '800' : 'normal',
              borderRadius: 'var(--border-radius)',
              cursor: 'pointer',
              fontSize: 'var(--font-size-base)'
            }}
          >
            یادآورهای فعال ({activeCount})
          </button>

          <button
            type="button"
            role="tab"
            aria-selected={filter === 'inactive'}
            onClick={() => setFilter('inactive')}
            style={{
              padding: '10px 18px',
              minHeight: '48px',
              border: filter === 'inactive' ? '2px solid #18181b' : '1px solid var(--color-border)',
              backgroundColor: filter === 'inactive' ? '#18181b' : '#ffffff',
              color: filter === 'inactive' ? '#ffffff' : 'inherit',
              fontWeight: filter === 'inactive' ? '800' : 'normal',
              borderRadius: 'var(--border-radius)',
              cursor: 'pointer',
              fontSize: 'var(--font-size-base)'
            }}
          >
            یادآورهای غیرفعال ({inactiveCount})
          </button>
        </div>
      </WireframeSection>

      {/* Reminder Items List */}
      <WireframeSection
        title={`یادآورهای ${filter === 'all' ? 'ثبت‌شده' : filter === 'active' ? 'فعال' : 'غیرفعال'} (${filteredReminders.length} مورد)`}
      >
        {/* Empty State 1: No Reminders at all in system */}
        {reminders.length === 0 && (
          <div
            className="wf-empty-state"
            role="status"
            aria-label="هیچ یادآوری در سامانه ثبت نشده است"
            style={{ padding: '40px 20px', textAlign: 'center' }}
          >
            <div className="wf-empty-icon" aria-hidden="true">[∅]</div>
            <h3 style={{ fontSize: 'var(--font-size-lg)', fontWeight: '800', marginBottom: '8px' }}>
              هیچ یادآوری در سامانه ثبت نشده است
            </h3>
            <p style={{ color: 'var(--color-text-muted)', marginBottom: '20px' }}>
              با کلیک بر روی دکمه زیر، اولین یادآور دارویی یا معاینه خود را ایجاد نمایید.
            </p>
            <WireframeButton
              variant="primary"
              size="lg"
              style={{ minHeight: '52px' }}
              onClick={() => onNavigate('reminder-create')}
              ariaLabel="ایجاد و ثبت اولین یادآور"
            >
              + ثبت اولین یادآور
            </WireframeButton>
          </div>
        )}

        {/* Empty State 2: No Reminders matching selected filter */}
        {reminders.length > 0 && filteredReminders.length === 0 && (
          <div
            className="wf-empty-state"
            role="status"
            aria-label="موردی با این فیلتر یافت نشد"
            style={{ padding: '36px 20px', textAlign: 'center' }}
          >
            <div className="wf-empty-icon" aria-hidden="true">[∅]</div>
            <h3 style={{ fontSize: 'var(--font-size-lg)', fontWeight: '800', marginBottom: '8px' }}>
              هیچ یادآوری با فیلتر انتخابی ({filter === 'active' ? 'فعال' : 'غیرفعال'}) یافت نشد
            </h3>
            <p style={{ color: 'var(--color-text-muted)', marginBottom: '16px' }}>
              می‌توانید فیلتر را روی «همه یادآورها» قرار دهید یا یادآور جدیدی ثبت کنید.
            </p>
            <div style={{ display: 'flex', gap: '8px', justifyContent: 'center' }}>
              <WireframeButton variant="outline" onClick={() => setFilter('all')}>
                مشاهده همه یادآورها
              </WireframeButton>
              <WireframeButton variant="primary" onClick={() => onNavigate('reminder-create')}>
                + ثبت یادآور جدید
              </WireframeButton>
            </div>
          </div>
        )}

        {/* Populated List */}
        {filteredReminders.length > 0 && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }} role="list" aria-label="فهرست اقلام یادآور">
            {filteredReminders.map((reminder) => {
              const isActive = reminder.isActive;

              return (
                <div
                  key={reminder.id}
                  role="listitem"
                  style={{
                    border: isActive ? '2px solid #18181b' : '2px solid var(--color-border)',
                    backgroundColor: isActive ? '#ffffff' : '#f9fafb',
                    padding: '18px 20px',
                    borderRadius: 'var(--border-radius)',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    flexWrap: 'wrap',
                    gap: '16px',
                    opacity: isActive ? 1 : 0.85
                  }}
                >
                  {/* Left Column: Time & Details */}
                  <div style={{ display: 'flex', alignItems: 'center', gap: '16px', flexWrap: 'wrap' }}>
                    {/* Time Box */}
                    <div
                      style={{
                        border: '2px solid var(--color-border-dark)',
                        padding: '10px 14px',
                        textAlign: 'center',
                        minWidth: '95px',
                        backgroundColor: isActive ? '#f0f0f2' : '#e4e4e7'
                      }}
                    >
                      <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-muted)', fontWeight: 'bold' }}>
                        ساعت
                      </div>
                      <div style={{ fontWeight: '800', fontSize: 'var(--font-size-base)', direction: 'ltr' }}>
                        {reminder.time}
                      </div>
                    </div>

                    {/* Information */}
                    <div>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                        <h4 style={{ fontSize: 'var(--font-size-lg)', fontWeight: '800', margin: 0 }}>
                          {reminder.title}
                        </h4>
                        <span className="wf-tag" style={{ fontWeight: 'bold' }}>
                          {reminder.category || 'دارو'}
                        </span>
                        <span className="wf-tag" style={{ fontSize: '0.8rem' }}>
                          تکرار: {reminder.repetition}
                        </span>
                        <span
                          className="wf-tag"
                          style={{
                            border: isActive ? '2px solid #166534' : '2px solid #991b1b',
                            backgroundColor: isActive ? '#f0fdf4' : '#fef2f2',
                            color: isActive ? '#14532d' : '#7f1d1d',
                            fontWeight: 'bold'
                          }}
                        >
                          {isActive ? 'وضعیت: [✓ فعال]' : 'وضعیت: [⊘ غیرفعال]'}
                        </span>
                      </div>

                      {reminder.description && (
                        <p style={{ fontSize: 'var(--font-size-sm)', color: 'var(--color-text-muted)', marginTop: '6px', marginBottom: 0 }}>
                          {reminder.description}
                        </p>
                      )}

                      <div style={{ fontSize: 'var(--font-size-xs)', color: 'var(--color-text-light)', marginTop: '6px' }}>
                        تاریخ: {reminder.date} {reminder.alertType ? `| روش اعلان: ${reminder.alertType}` : ''} | شناسه: {reminder.id}
                      </div>
                    </div>
                  </div>

                  {/* Right Column: Actions (Edit, Delete, Toggle Status) */}
                  <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                    {/* Toggle Status Action */}
                    <WireframeButton
                      variant={isActive ? 'outline' : 'secondary'}
                      style={{ minHeight: '44px' }}
                      onClick={() => handleToggleStatus(reminder.id, reminder.title)}
                      ariaLabel={isActive ? `غیرفعال‌سازی یادآور ${reminder.title}` : `فعال‌سازی یادآور ${reminder.title}`}
                    >
                      {isActive ? 'غیرفعال‌سازی [⊘]' : 'فعال‌سازی [✓]'}
                    </WireframeButton>

                    {/* Edit Action */}
                    <WireframeButton
                      variant="primary"
                      style={{ minHeight: '44px' }}
                      onClick={() => onNavigate('reminder-edit', { reminderId: reminder.id })}
                      ariaLabel={`ویرایش یادآور ${reminder.title}`}
                    >
                      ویرایش
                    </WireframeButton>

                    {/* Delete Action */}
                    <WireframeButton
                      variant="outline"
                      style={{ minHeight: '44px', borderColor: '#991b1b', color: '#991b1b' }}
                      onClick={() => setReminderToDelete(reminder)}
                      ariaLabel={`حذف یادآور ${reminder.title}`}
                    >
                      حذف
                    </WireframeButton>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </WireframeSection>
    </div>
  );
}
