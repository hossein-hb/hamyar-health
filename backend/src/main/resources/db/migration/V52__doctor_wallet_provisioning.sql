-- The dedicated doctor wallet reuses the existing doctor financial account and its immutable
-- ledger so balances stay single-source-of-truth with appointment allocations, cancellations,
-- and withdrawals. This migration only provisions the zero-balance wallet row for any doctor
-- that is still missing one. Existing accounts, balances, and ledger rows are untouched.

INSERT INTO doctor_financial_accounts (doctor_id)
SELECT d.id
FROM doctors d
ON CONFLICT (doctor_id) DO NOTHING;
