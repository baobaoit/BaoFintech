package io.github.baobaoit.baofintech.card;

/**
 * Proof that the card itself asked for a payment.
 *
 * @param signedAt seconds since 1970-01-01T00:00Z. A written time has several forms, which would be
 *     signed differently
 * @param value the signature as Base64, not blank
 */
record CardSignature(long signedAt, String value) {

    CardSignature {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("signature is required");
        }
    }
}
