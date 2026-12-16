-- =====================================================================
-- Phase 1 SQL practice: run these in SQL Developer Web (Autonomous DB)
-- or the H2 console (http://localhost:8080/h2-console, JDBC URL
-- jdbc:h2:mem:securepay). Make a few transfers through the API first.
-- Try writing each query yourself before reading the answer.
-- =====================================================================

-- 1. JOIN: list every account with its holder's name and email.
SELECT a.account_no, u.full_name, u.email, a.balance, a.status
FROM accounts a
JOIN app_users u ON u.id = a.user_id
ORDER BY a.account_no;

-- 2. AGGREGATE: total money sent and received per account.
SELECT a.account_no,
       SUM(CASE WHEN l.direction = 'DEBIT'  THEN l.amount ELSE 0 END) AS total_sent,
       SUM(CASE WHEN l.direction = 'CREDIT' THEN l.amount ELSE 0 END) AS total_received,
       COUNT(*) AS entries
FROM accounts a
JOIN ledger_entries l ON l.account_id = a.id
GROUP BY a.account_no
ORDER BY total_sent DESC;

-- 3. LEFT JOIN: accounts that have never sent money (anti-join).
SELECT a.account_no
FROM accounts a
LEFT JOIN fund_transfers f ON f.from_account_id = a.id
WHERE f.id IS NULL;

-- 4. WINDOW FUNCTION: running balance for one account, recomputed from the ledger.
--    Compare running_balance with balance_after: they must match.
SELECT l.id, f.txn_ref, l.direction, l.amount, l.balance_after,
       SUM(CASE WHEN l.direction = 'CREDIT' THEN l.amount ELSE -l.amount END)
           OVER (ORDER BY l.id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS running_balance
FROM ledger_entries l
JOIN fund_transfers f ON f.id = l.transfer_id
JOIN accounts a ON a.id = l.account_id
WHERE a.account_no = 'SP1000000001'
ORDER BY l.id;

-- 5. RECONCILIATION (banks run this every night):
--    accounts whose cached balance doesn't match the ledger. Should return 0 rows.
--    (Treasury is excluded because its opening float has no ledger row.)
SELECT a.account_no, a.balance,
       COALESCE(SUM(CASE WHEN l.direction = 'CREDIT' THEN l.amount ELSE -l.amount END), 0) AS ledger_balance
FROM accounts a
LEFT JOIN ledger_entries l ON l.account_id = a.id
WHERE a.account_no <> 'SP0000000000'
GROUP BY a.account_no, a.balance
HAVING a.balance <> COALESCE(SUM(CASE WHEN l.direction = 'CREDIT' THEN l.amount ELSE -l.amount END), 0);

-- 6. DOUBLE-ENTRY CHECK: every transfer must have debits == credits.
SELECT transfer_id,
       SUM(CASE WHEN direction = 'DEBIT'  THEN amount ELSE 0 END) AS debits,
       SUM(CASE WHEN direction = 'CREDIT' THEN amount ELSE 0 END) AS credits
FROM ledger_entries
GROUP BY transfer_id
HAVING SUM(CASE WHEN direction = 'DEBIT' THEN amount ELSE -amount END) <> 0;

-- 7. RANKING: top 3 transfers per sender (ROW_NUMBER partitioned by account).
SELECT * FROM (
    SELECT a.account_no, f.txn_ref, f.amount,
           ROW_NUMBER() OVER (PARTITION BY f.from_account_id ORDER BY f.amount DESC) AS rn
    FROM fund_transfers f
    JOIN accounts a ON a.id = f.from_account_id
) WHERE rn <= 3;

-- 8. DAILY VOLUME (Oracle): transfers and value per day.
SELECT TRUNC(created_at) AS txn_day, COUNT(*) AS txn_count, SUM(amount) AS txn_value
FROM fund_transfers
GROUP BY TRUNC(created_at)
ORDER BY txn_day DESC;

-- 9. EXPLAIN PLAN (Oracle only): see whether the statement query uses ix_le_account.
EXPLAIN PLAN FOR
    SELECT * FROM ledger_entries WHERE account_id = 2 ORDER BY id DESC FETCH FIRST 20 ROWS ONLY;
SELECT * FROM TABLE(DBMS_XPLAN.DISPLAY);

-- 10. TRANSACTIONS BY HAND (Oracle, two SQL Developer tabs = two sessions):
--   Tab A:  SELECT * FROM accounts WHERE account_no = 'SP1000000001' FOR UPDATE;
--   Tab B:  UPDATE accounts SET balance = balance - 1 WHERE account_no = 'SP1000000001';
--           -> Tab B hangs: it is waiting for Tab A's row lock.
--   Tab A:  ROLLBACK;   -> Tab B continues. Then ROLLBACK in Tab B too.
--   This is exactly what findByAccountNoForUpdate() does inside TransferService.
