-- Support ticket notifications: TICKET_UPDATED points at a TICKET entity.
ALTER TABLE notifications DROP CONSTRAINT ck_notifications_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_type CHECK (type IN (
    'REMINDER_DUE', 'APPOINTMENT_BOOKED', 'APPOINTMENT_RESCHEDULED', 'APPOINTMENT_CANCELLED',
    'APPOINTMENT_COMPLETED', 'DOCTOR_VERIFIED', 'DOCTOR_REJECTED', 'TEST', 'OTP',
    'TICKET_UPDATED'));

ALTER TABLE notifications DROP CONSTRAINT ck_notifications_entity_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notifications_entity_type CHECK (entity_type IS NULL
    OR entity_type IN ('REMINDER', 'APPOINTMENT', 'DOCTOR', 'TICKET'));
