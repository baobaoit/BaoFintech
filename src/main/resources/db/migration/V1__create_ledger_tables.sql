CREATE TABLE account (
    id   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    type text NOT NULL,
    CONSTRAINT account_type_known CHECK (type IN ('CUSTOMER', 'MERCHANT', 'BANK_CASH'))
);

CREATE TABLE ledger_transaction (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    type       text NOT NULL,
    reason     text NOT NULL,
    created_by text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ledger_transaction_type_known CHECK (type IN ('DEPOSIT', 'PAYMENT'))
);

-- These constraints cannot catch a transaction with only one line, or two lines
-- with different amounts. The code that writes the lines must prevent both.
CREATE TABLE ledger_line (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transaction_id bigint NOT NULL,
    account_id     bigint NOT NULL,
    side           text NOT NULL,
    amount         bigint NOT NULL,
    CONSTRAINT ledger_line_transaction_fk FOREIGN KEY (transaction_id) REFERENCES ledger_transaction (id),
    CONSTRAINT ledger_line_account_fk FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT ledger_line_side_known CHECK (side IN ('DEBIT', 'CREDIT')),
    CONSTRAINT ledger_line_amount_positive CHECK (amount > 0),
    CONSTRAINT ledger_line_one_per_side UNIQUE (transaction_id, side)
);

COMMENT ON COLUMN ledger_line.amount IS 'Whole VND';
