package io.github.baobaoit.baofintech.card;

/**
 * A collection with the proof that the merchant asked for it.
 *
 * @param collection what the merchant asks
 * @param signature the signature of the merchant as Base64, not blank
 */
record SignedCollection(CardCollection collection, String signature) {

    SignedCollection {
        if (signature == null || signature.isBlank()) {
            throw new IllegalArgumentException("signature is required");
        }
    }
}
