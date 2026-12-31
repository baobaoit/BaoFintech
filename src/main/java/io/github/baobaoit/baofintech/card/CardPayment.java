package io.github.baobaoit.baofintech.card;

/**
 * What a terminal asks when a customer pays by card.
 *
 * @param terminalId the terminal that asks, at most 64 letters, digits and dashes
 * @param code names the payment, unique for this terminal, so that sending it again does not pay again;
 *     at most 64 letters, digits and dashes
 * @param token the card that pays
 * @param merchantId the ledger account the money is promised to
 * @param amount whole VND, greater than zero
 */
record CardPayment(String terminalId, String code, CardToken token, long merchantId, long amount) {

    CardPayment {
        Name.check(terminalId, "terminal");
        Name.check(code, "code");
        require(token != null, "card token is required");
        require(amount > 0, "amount must be greater than zero: " + amount);
    }

    // One value on each line. No value contains a line break, so two payments never have the same text.
    String textToSign(long signedAt) {
        return String.join("\n", terminalId, code, token.value(), Long.toString(merchantId),
                Long.toString(amount), Long.toString(signedAt));
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new IllegalArgumentException(message);
        }
    }
}
