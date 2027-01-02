ALTER TABLE terminal ADD COLUMN blocked boolean NOT NULL DEFAULT false;

COMMENT ON COLUMN terminal.blocked IS 'Stops new payments, for example after a theft. Money held before is still collected';
