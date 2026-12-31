ALTER TABLE card ADD COLUMN public_key text;

COMMENT ON COLUMN card.public_key IS
    'Ed25519 public key in X.509 form, as Base64. The private key never leaves the card. Null until the card has one';
