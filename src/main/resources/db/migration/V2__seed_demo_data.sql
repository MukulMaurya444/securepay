-- =====================================================================
-- V2: Demo data so you can call the API immediately.
-- Opening balances are posted as an "opening" transfer from a bank
-- funding account, so the ledger always reconciles with balances.
-- =====================================================================

INSERT INTO app_users (full_name, email, mobile) VALUES ('SecurePay Treasury', 'treasury@securepay.local', '9000000000');
INSERT INTO app_users (full_name, email, mobile) VALUES ('Asha Verma',  'asha@example.com',  '9000000001');
INSERT INTO app_users (full_name, email, mobile) VALUES ('Rohan Mehta', 'rohan@example.com', '9000000002');

-- Treasury starts with 1,00,00,000 (no ledger row: it is the funding source)
INSERT INTO accounts (user_id, account_no, balance)
    SELECT id, 'SP0000000000', 10000000 FROM app_users WHERE email = 'treasury@securepay.local';
INSERT INTO accounts (user_id, account_no, balance)
    SELECT id, 'SP1000000001', 0 FROM app_users WHERE email = 'asha@example.com';
INSERT INTO accounts (user_id, account_no, balance)
    SELECT id, 'SP1000000002', 0 FROM app_users WHERE email = 'rohan@example.com';

-- Opening credit for Asha: 50,000
INSERT INTO fund_transfers (txn_ref, from_account_id, to_account_id, amount, currency, status, idempotency_key, remarks)
    SELECT 'OPEN-ASHA', t.id, a.id, 50000, 'INR', 'SUCCESS', 'seed-open-asha', 'Opening balance'
    FROM accounts t, accounts a WHERE t.account_no = 'SP0000000000' AND a.account_no = 'SP1000000001';
UPDATE accounts SET balance = balance - 50000 WHERE account_no = 'SP0000000000';
UPDATE accounts SET balance = balance + 50000 WHERE account_no = 'SP1000000001';
INSERT INTO ledger_entries (transfer_id, account_id, direction, amount, balance_after)
    SELECT f.id, f.from_account_id, 'DEBIT', 50000, 9950000 FROM fund_transfers f WHERE f.txn_ref = 'OPEN-ASHA';
INSERT INTO ledger_entries (transfer_id, account_id, direction, amount, balance_after)
    SELECT f.id, f.to_account_id, 'CREDIT', 50000, 50000 FROM fund_transfers f WHERE f.txn_ref = 'OPEN-ASHA';

-- Opening credit for Rohan: 20,000
INSERT INTO fund_transfers (txn_ref, from_account_id, to_account_id, amount, currency, status, idempotency_key, remarks)
    SELECT 'OPEN-ROHAN', t.id, r.id, 20000, 'INR', 'SUCCESS', 'seed-open-rohan', 'Opening balance'
    FROM accounts t, accounts r WHERE t.account_no = 'SP0000000000' AND r.account_no = 'SP1000000002';
UPDATE accounts SET balance = balance - 20000 WHERE account_no = 'SP0000000000';
UPDATE accounts SET balance = balance + 20000 WHERE account_no = 'SP1000000002';
INSERT INTO ledger_entries (transfer_id, account_id, direction, amount, balance_after)
    SELECT f.id, f.from_account_id, 'DEBIT', 20000, 9930000 FROM fund_transfers f WHERE f.txn_ref = 'OPEN-ROHAN';
INSERT INTO ledger_entries (transfer_id, account_id, direction, amount, balance_after)
    SELECT f.id, f.to_account_id, 'CREDIT', 20000, 20000 FROM fund_transfers f WHERE f.txn_ref = 'OPEN-ROHAN';
