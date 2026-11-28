-- Family contacts are gone: notifications now reach the account owner only, so the contact,
-- consent-settings and delivery-log tables have no owner and are dropped. The in-app feed stays,
-- with the family event type replaced by the OTP type of the auth flow.

DROP TABLE IF EXISTS notification_deliveries;
DROP TABLE IF EXISTS notification_settings;
DROP TABLE IF EXISTS family_contacts;

ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type CHECK (type IN (
    'REMINDER_DUE', 'APPOINTMENT_BOOKED', 'APPOINTMENT_RESCHEDULED', 'APPOINTMENT_CANCELLED',
    'APPOINTMENT_COMPLETED', 'DOCTOR_VERIFIED', 'DOCTOR_REJECTED', 'TEST', 'OTP'));

ALTER TABLE reminders DROP COLUMN IF EXISTS notify_family;
