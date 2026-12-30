-- Fake data to try the API on your own machine. It DELETES every account first, so
-- running it again starts over. It is not a migration, so it never runs by itself.
TRUNCATE account, ledger_transaction, hold RESTART IDENTITY CASCADE;

-- Account 1 is the bank's cash, 2 a customer, 3 a merchant.
INSERT INTO account (type) VALUES ('BANK_CASH'), ('CUSTOMER'), ('MERCHANT');

-- The customer puts 100,000 into the account.
INSERT INTO ledger_transaction (type, reason, created_by) VALUES ('DEPOSIT', 'Cash at the counter', 'teller-1');
INSERT INTO ledger_line (transaction_id, account_id, side, amount)
VALUES (1, 1, 'DEBIT', 100000), (1, 2, 'CREDIT', 100000);

INSERT INTO card (token, account_id, locked, last_day)
VALUES ('card-1', 2, false, '2099-12-31'), ('card-2', 2, true, '2099-12-31');
