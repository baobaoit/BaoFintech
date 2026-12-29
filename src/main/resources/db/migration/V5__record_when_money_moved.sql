-- now() is the time the database transaction started. A payment that waited for a
-- lock would look older than the deposit it spent.
ALTER TABLE ledger_transaction ALTER COLUMN created_at SET DEFAULT clock_timestamp();
