CREATE TABLE notifications (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    user_id BIGINT NOT NULL,

    type VARCHAR(30) NOT NULL,
    title VARCHAR(200) NOT NULL,
    body VARCHAR(1000) NOT NULL,

    entity_type VARCHAR(30),
    entity_id BIGINT,

    is_read BOOLEAN NOT NULL DEFAULT FALSE,

    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_notifications_user
        FOREIGN KEY (user_id)
        REFERENCES users (id)
        ON DELETE CASCADE,

    CONSTRAINT ck_notifications_type
        CHECK (type IN (
            'REMINDER_DUE',
            'APPOINTMENT_BOOKED',
            'APPOINTMENT_RESCHEDULED',
            'APPOINTMENT_CANCELLED',
            'APPOINTMENT_COMPLETED',
            'FAMILY_NOTIFICATION_SENT',
            'DOCTOR_VERIFIED',
            'DOCTOR_REJECTED',
            'TEST'
        )),

    CONSTRAINT ck_notifications_entity_type
        CHECK (
            entity_type IS NULL
            OR entity_type IN ('REMINDER', 'APPOINTMENT', 'DOCTOR')
        )
);

CREATE INDEX ix_notifications_user_created
    ON notifications (user_id, created_at DESC);

CREATE INDEX ix_notifications_user_unread
    ON notifications (user_id, is_read)
    WHERE is_read = FALSE;
