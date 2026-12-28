-- A reversal undoes one earlier transaction by moving the money back. These
-- constraints cannot stop a reversal of a reversal. The code must refuse that.
ALTER TABLE ledger_transaction
    ADD COLUMN reversed_transaction_id bigint,
    DROP CONSTRAINT ledger_transaction_type_known,
    ADD CONSTRAINT ledger_transaction_type_known CHECK (type IN ('DEPOSIT', 'PAYMENT', 'REVERSAL')),
    ADD CONSTRAINT ledger_transaction_reversal_link
        CHECK ((type = 'REVERSAL') = (reversed_transaction_id IS NOT NULL)),
    ADD CONSTRAINT ledger_transaction_reversed_fk
        FOREIGN KEY (reversed_transaction_id) REFERENCES ledger_transaction (id),
    ADD CONSTRAINT ledger_transaction_reversed_once UNIQUE (reversed_transaction_id);

-- Two transactions can have the same accounts and amount, so a resend can only
-- be told apart by the transaction it reverses.
ALTER TABLE processed_code
    ADD COLUMN reversed_transaction_id bigint,
    ADD CONSTRAINT processed_code_reversal_link
        CHECK ((type = 'REVERSAL') = (reversed_transaction_id IS NOT NULL)),
    ADD CONSTRAINT processed_code_reversed_fk
        FOREIGN KEY (reversed_transaction_id) REFERENCES ledger_transaction (id);
