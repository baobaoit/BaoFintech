-- The account must be of type MERCHANT, which these constraints cannot check.
CREATE TABLE merchant (
    account_id bigint NOT NULL,
    CONSTRAINT merchant_pk PRIMARY KEY (account_id),
    CONSTRAINT merchant_account_fk FOREIGN KEY (account_id) REFERENCES account (id)
);

CREATE TABLE terminal (
    id          text NOT NULL,
    merchant_id bigint NOT NULL,
    public_key  text NOT NULL,
    CONSTRAINT terminal_pk PRIMARY KEY (id),
    CONSTRAINT terminal_merchant_fk FOREIGN KEY (merchant_id) REFERENCES merchant (account_id)
);

COMMENT ON COLUMN merchant.account_id IS 'The ledger account that gets the money. It also names the merchant';
COMMENT ON COLUMN terminal.public_key IS
    'Ed25519 public key in X.509 form, as Base64. The private key never leaves the terminal';
