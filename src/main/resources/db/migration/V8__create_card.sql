-- The account must belong to a customer, which these constraints cannot check.
-- The ledger refuses to hold money of any other account.
CREATE TABLE card (
    token      text NOT NULL,
    account_id bigint NOT NULL,
    locked     boolean NOT NULL DEFAULT false,
    last_day   date NOT NULL,
    CONSTRAINT card_pk PRIMARY KEY (token),
    CONSTRAINT card_account_fk FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT card_token_is_no_card_number CHECK (token !~ '^[0-9 -]{12,}$')
);

COMMENT ON COLUMN card.token IS 'Names the card. Made for this project, never a card number';
COMMENT ON COLUMN card.last_day IS 'The card can still be used on this day';
