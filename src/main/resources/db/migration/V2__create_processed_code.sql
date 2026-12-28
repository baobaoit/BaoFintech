-- One row for each code that got an answer. The other columns keep what was
-- asked, so that a resend with different content can be told apart.
CREATE TABLE processed_code (
    sender_id         text NOT NULL,
    code              text NOT NULL,
    type              text NOT NULL,
    debit_account_id  bigint NOT NULL,
    credit_account_id bigint NOT NULL,
    amount            bigint NOT NULL,
    transaction_id    bigint,
    CONSTRAINT processed_code_pk PRIMARY KEY (sender_id, code),
    CONSTRAINT processed_code_debit_account_fk FOREIGN KEY (debit_account_id) REFERENCES account (id),
    CONSTRAINT processed_code_credit_account_fk FOREIGN KEY (credit_account_id) REFERENCES account (id),
    CONSTRAINT processed_code_transaction_fk FOREIGN KEY (transaction_id) REFERENCES ledger_transaction (id)
);

COMMENT ON COLUMN processed_code.amount IS 'Whole VND';
COMMENT ON COLUMN processed_code.transaction_id IS 'Null when the request was refused, because a refusal writes no transaction';
