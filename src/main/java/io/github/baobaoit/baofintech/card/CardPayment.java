package io.github.baobaoit.baofintech.card;

/**
 * What a terminal asks when a customer pays by card.
 *
 * @param terminalId the terminal that asks, not blank
 * @param code names the payment, unique for this terminal, so that sending it again does not pay again
 * @param token the card that pays
 * @param merchantId the ledger account the money is promised to
 * @param amount whole VND, greater than zero
 */
record CardPayment(String terminalId, String code, CardToken token, long merchantId, long amount) {

    CardPayment {
        require(terminalId != null && !terminalId.isBlank(), "terminal is required");
        require(code != null && !code.isBlank(), "code is required");
        require(token != null, "card token is required");
        require(amount > 0, "amount must be greater than zero: " + amount);
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new IllegalArgumentException(message);
        }
    }
}
