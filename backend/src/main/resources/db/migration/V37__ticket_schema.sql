-- Support tickets: patient and doctor tickets about wallet transactions, appointments/sessions or
-- other problems, with a message thread for admin replies.

-- ---------------------------------------------------------------------------
-- Tickets
-- ---------------------------------------------------------------------------
CREATE TABLE ticket (
    id                  BIGINT       GENERATED ALWAYS AS IDENTITY,
    user_id             BIGINT       NOT NULL,
    category            VARCHAR(30)  NOT NULL,
    subject             VARCHAR(150) NOT NULL,
    description         TEXT         NOT NULL,
    status              VARCHAR(15)  NOT NULL DEFAULT 'OPEN',
    priority            VARCHAR(10),
    issue_type          VARCHAR(30)  NOT NULL,
    wallet_transaction_id BIGINT,
    doctor_financial_transaction_id BIGINT,
    appointment_id      BIGINT,
    assigned_to         BIGINT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    resolved_at         TIMESTAMPTZ,
    CONSTRAINT pk_ticket PRIMARY KEY (id),
    CONSTRAINT fk_ticket_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_ticket_wallet_transaction FOREIGN KEY (wallet_transaction_id)
        REFERENCES wallet_transactions (id) ON DELETE RESTRICT,
    CONSTRAINT fk_ticket_doctor_financial_transaction FOREIGN KEY (doctor_financial_transaction_id)
        REFERENCES doctor_financial_transactions (id) ON DELETE RESTRICT,
    CONSTRAINT fk_ticket_appointment FOREIGN KEY (appointment_id)
        REFERENCES appointments (id) ON DELETE RESTRICT,
    CONSTRAINT fk_ticket_assigned_to FOREIGN KEY (assigned_to)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_ticket_category
        CHECK (category IN ('WALLET_TRANSACTION', 'APPOINTMENT_SESSION', 'OTHER')),
    CONSTRAINT ck_ticket_status
        CHECK (status IN ('OPEN', 'IN_REVIEW', 'RESOLVED', 'REJECTED')),
    CONSTRAINT ck_ticket_priority
        CHECK (priority IS NULL OR priority IN ('LOW', 'MEDIUM', 'HIGH')),
    CONSTRAINT ck_ticket_issue_type
        CHECK (issue_type IN (
            'FAILED_WITHDRAWAL', 'MONEY_DEDUCTED', 'FAILED_DEPOSIT', 'FAILED_REFUND',
            'EARNINGS_NOT_CREDITED',
            'DOCTOR_NO_SHOW', 'POOR_INTERNET_QUALITY', 'REFUND_REQUEST',
            'PATIENT_NO_SHOW', 'PATIENT_POOR_INTERNET_QUALITY', 'SESSION_TECHNICAL_ISSUE',
            'OTHER'
        )),
    CONSTRAINT ck_ticket_subject
        CHECK (length(btrim(subject)) BETWEEN 1 AND 150),
    CONSTRAINT ck_ticket_description
        CHECK (length(btrim(description)) BETWEEN 10 AND 2000),
    CONSTRAINT ck_ticket_issue_type_category CHECK (
        (category = 'WALLET_TRANSACTION'
            AND issue_type IN ('FAILED_WITHDRAWAL', 'MONEY_DEDUCTED', 'FAILED_DEPOSIT',
                'FAILED_REFUND', 'EARNINGS_NOT_CREDITED'))
        OR (category = 'APPOINTMENT_SESSION'
            AND issue_type IN ('DOCTOR_NO_SHOW', 'POOR_INTERNET_QUALITY', 'REFUND_REQUEST',
                'PATIENT_NO_SHOW', 'PATIENT_POOR_INTERNET_QUALITY', 'SESSION_TECHNICAL_ISSUE',
                'OTHER'))
        OR (category = 'OTHER' AND issue_type = 'OTHER')
    ),
    CONSTRAINT ck_ticket_wallet_link CHECK (
        wallet_transaction_id IS NULL OR category = 'WALLET_TRANSACTION'
    ),
    CONSTRAINT ck_ticket_doctor_financial_link CHECK (
        doctor_financial_transaction_id IS NULL OR category = 'WALLET_TRANSACTION'
    ),
    CONSTRAINT ck_ticket_single_financial_reference CHECK (
        wallet_transaction_id IS NULL OR doctor_financial_transaction_id IS NULL
    ),
    CONSTRAINT ck_ticket_appointment_link CHECK (
        appointment_id IS NULL OR category = 'APPOINTMENT_SESSION'
    ),
    CONSTRAINT ck_ticket_resolved_at CHECK (
        (status IN ('RESOLVED', 'REJECTED') AND resolved_at IS NOT NULL)
        OR (status IN ('OPEN', 'IN_REVIEW') AND resolved_at IS NULL)
    )
);
CREATE INDEX ix_ticket_user_id ON ticket (user_id, created_at DESC);
CREATE INDEX ix_ticket_status ON ticket (status);
CREATE INDEX ix_ticket_category ON ticket (category);
CREATE INDEX ix_ticket_assigned_to ON ticket (assigned_to) WHERE assigned_to IS NOT NULL;
CREATE INDEX ix_ticket_wallet_transaction ON ticket (wallet_transaction_id)
    WHERE wallet_transaction_id IS NOT NULL;
CREATE INDEX ix_ticket_doctor_financial_transaction ON ticket (doctor_financial_transaction_id)
    WHERE doctor_financial_transaction_id IS NOT NULL;
CREATE INDEX ix_ticket_appointment ON ticket (appointment_id)
    WHERE appointment_id IS NOT NULL;

-- ---------------------------------------------------------------------------
-- Ticket messages (admin replies and follow-ups)
-- ---------------------------------------------------------------------------
CREATE TABLE ticket_message (
    id         BIGINT      GENERATED ALWAYS AS IDENTITY,
    ticket_id  BIGINT      NOT NULL,
    sender_id  BIGINT      NOT NULL,
    message    TEXT        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_ticket_message PRIMARY KEY (id),
    CONSTRAINT fk_ticket_message_ticket FOREIGN KEY (ticket_id)
        REFERENCES ticket (id) ON DELETE CASCADE,
    CONSTRAINT fk_ticket_message_sender FOREIGN KEY (sender_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_ticket_message_text CHECK (length(btrim(message)) > 0)
);
CREATE INDEX ix_ticket_message_ticket_created
    ON ticket_message (ticket_id, created_at, id);
