-- Provision only missing internal accounts for legacy users. Existing balances,
-- transactions, allocations, and account history are deliberately untouched.
INSERT INTO wallets (user_id)
SELECT u.id
FROM users u
JOIN roles r ON r.id = u.role_id
WHERE r.name = 'PATIENT'
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO doctor_financial_accounts (doctor_id)
SELECT d.id
FROM doctors d
ON CONFLICT (doctor_id) DO NOTHING;

-- V19 normally creates this singleton. Reinsert only if absent; never reset its balance.
INSERT INTO platform_financial_accounts (id, name)
VALUES (1, 'HAMYAR')
ON CONFLICT (id) DO NOTHING;
