package io.github.baobaoit.baofintech.card;

/**
 * A payment with the proof of who asked for it.
 *
 * @param payment what the terminal asks
 * @param cardSignature proves that the card pays
 * @param terminalSignature proves that the terminal sent this, as Base64 and not blank. It covers the same
 *     text as the signature of the card
 */
record SignedPayment(CardPayment payment, CardSignature cardSignature, String terminalSignature) {

    SignedPayment {
        if (terminalSignature == null || terminalSignature.isBlank()) {
            throw new IllegalArgumentException("terminal signature is required");
        }
    }

    String text() {
        return payment.textToSign(cardSignature.signedAt());
    }
}
