-- Reading one balance would otherwise read the lines of every account.
CREATE INDEX ledger_line_account_idx ON ledger_line (account_id);
