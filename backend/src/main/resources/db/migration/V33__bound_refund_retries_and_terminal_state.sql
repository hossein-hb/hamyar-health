-- Limit simulated gateway refunds to five total claims, including the initial attempt.
-- Existing due PENDING/FAILED rows below the limit remain eligible for processing.
ALTER TABLE refund_transactions
    DROP CONSTRAINT ck_refund_status;

UPDATE refund_transactions
   SET status = 'EXHAUSTED',
       failure_code = COALESCE(failure_code, 'REFUND_RETRY_EXHAUSTED'),
       failure_message = COALESCE(failure_message,
           'Automatic refund attempts were exhausted during migration.'),
       claimed_at = NULL,
       claim_token = NULL,
       completed_at = COALESCE(completed_at, updated_at, now()),
       updated_at = now()
 WHERE status IN ('PENDING', 'FAILED')
   AND attempt_count >= 5;

ALTER TABLE refund_transactions
    ADD CONSTRAINT ck_refund_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'SUCCEEDED', 'FAILED', 'EXHAUSTED'));
