-- One row for each payment that got an answer. The first columns keep what was
-- asked, so that a resend with different content can be told apart. A refused
-- payment may name a merchant that does not exist, so nothing checks merchant_id.
CREATE TABLE card_payment (
    terminal_id text NOT NULL,
    code        text NOT NULL,
    card_token  text NOT NULL,
    merchant_id bigint NOT NULL,
    amount      bigint NOT NULL,
    hold_id     bigint,
    refusal     text,
    CONSTRAINT card_payment_pk PRIMARY KEY (terminal_id, code),
    CONSTRAINT card_payment_card_fk FOREIGN KEY (card_token) REFERENCES card (token),
    CONSTRAINT card_payment_hold_fk FOREIGN KEY (hold_id) REFERENCES hold (id),
    CONSTRAINT card_payment_one_answer CHECK (num_nonnulls(hold_id, refusal) = 1)
);

COMMENT ON COLUMN card_payment.amount IS 'Whole VND';
COMMENT ON COLUMN card_payment.hold_id IS 'Null when the payment was refused';
COMMENT ON COLUMN card_payment.refusal IS 'Why it was refused, or null when it was accepted';
