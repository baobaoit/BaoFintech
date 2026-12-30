package io.github.baobaoit.baofintech.card;

/** What the card function needs from the ledger, so that only the adapter knows the types of the ledger. */
interface Ledger {

    /**
     * Holds the amount of a payment for its merchant, in the current database transaction.
     *
     * @param payment the merchant, the amount, and the terminal and code that make a repeat harmless
     * @param accountId the ledger account that pays
     * @return accepted with the new hold, or refused when too little money is available
     * @throws IllegalArgumentException if the merchant does not exist, the amount is too large, or the
     *     ledger already used the code for a different request
     */
    CardPaymentResult hold(CardPayment payment, long accountId);
}
