ALTER TABLE merchant ADD COLUMN public_key text;

COMMENT ON COLUMN merchant.public_key IS
    'Ed25519 public key in X.509 form, as Base64, to check who collects. Null until the merchant has one';
