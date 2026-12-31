package io.github.baobaoit.baofintech.card;

import java.time.Instant;

/**
 * Proof that the card itself asked for a payment.
 *
 * @param signedAt seconds since 1970-01-01T00:00Z. A written time has several forms, which would be
 *     signed differently
 * @param value the signature as Base64, not blank
 */
record CardSignature(long signedAt, String value) {

    private static final int MAX_AGE_SECONDS = 5 * 60;

    CardSignature {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("signature is required");
        }
    }

    // Limits how long a copied request can be used. A clock that runs ahead is allowed the same difference.
    boolean isRecentAt(Instant now) {
        long age = now.getEpochSecond() - signedAt;
        return age >= -MAX_AGE_SECONDS && age <= MAX_AGE_SECONDS;
    }
}
