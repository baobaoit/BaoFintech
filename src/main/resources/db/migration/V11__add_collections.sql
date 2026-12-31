-- A collection moves the money of one hold to the merchant. The transaction itself
-- closes the hold, so that money cannot move without closing it, or the other way
-- round. These constraints cannot see that the amount or the accounts differ from
-- the hold. The code must check that.
ALTER TABLE ledger_transaction
    ADD COLUMN collected_hold_id bigint,
    DROP CONSTRAINT ledger_transaction_type_known,
    ADD CONSTRAINT ledger_transaction_type_known
        CHECK (type IN ('DEPOSIT', 'PAYMENT', 'REVERSAL', 'COLLECTION')),
    ADD CONSTRAINT ledger_transaction_collection_link
        CHECK ((type = 'COLLECTION') = (collected_hold_id IS NOT NULL)),
    ADD CONSTRAINT ledger_transaction_collected_fk FOREIGN KEY (collected_hold_id) REFERENCES hold (id),
    ADD CONSTRAINT ledger_transaction_collected_once UNIQUE (collected_hold_id);

-- Two holds can have the same accounts and amount, so a resend can only be told
-- apart by the hold it collects.
ALTER TABLE processed_code
    DROP CONSTRAINT processed_code_hold_link,
    ADD CONSTRAINT processed_code_hold_link
        CHECK (CASE type
            WHEN 'HOLD' THEN transaction_id IS NULL
            WHEN 'COLLECTION' THEN hold_id IS NOT NULL
            ELSE hold_id IS NULL
        END);

COMMENT ON COLUMN processed_code.hold_id IS
    'The new hold, or the hold to collect. Null when a hold was refused, and for every other type';
