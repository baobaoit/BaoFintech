-- A promise of part of a customer's money to one merchant. No money has moved, so
-- it is not a ledger line. These constraints cannot tell a customer account from a
-- merchant account, and cannot see the balance. The code must check both.
CREATE TABLE hold (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id bigint NOT NULL,
    merchant_id bigint NOT NULL,
    amount      bigint NOT NULL,
    reason      text NOT NULL,
    created_by  text NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT clock_timestamp(),
    expires_at  timestamptz NOT NULL,
    CONSTRAINT hold_customer_fk FOREIGN KEY (customer_id) REFERENCES account (id),
    CONSTRAINT hold_merchant_fk FOREIGN KEY (merchant_id) REFERENCES account (id),
    CONSTRAINT hold_amount_positive CHECK (amount > 0),
    CONSTRAINT hold_ends_after_start CHECK (expires_at > created_at)
);

COMMENT ON COLUMN hold.amount IS 'Whole VND';

-- Holds share this table with money movements, so that one code cannot ask for both.
ALTER TABLE processed_code
    ADD COLUMN hold_id bigint,
    ADD CONSTRAINT processed_code_hold_fk FOREIGN KEY (hold_id) REFERENCES hold (id),
    ADD CONSTRAINT processed_code_hold_link
        CHECK (CASE WHEN type = 'HOLD' THEN transaction_id IS NULL ELSE hold_id IS NULL END);

COMMENT ON COLUMN processed_code.transaction_id IS
    'Null when the request was refused or asked for a hold, because neither writes a transaction';
COMMENT ON COLUMN processed_code.hold_id IS 'Null when a hold was refused, and for every other type';
