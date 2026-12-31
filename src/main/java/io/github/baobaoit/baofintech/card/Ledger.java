package io.github.baobaoit.baofintech.card;

/** What the card function needs from the ledger, so that only the adapter knows the types of the ledger. */
interface Ledger {

    /**
     * Holds the amount of a payment for its merchant, in the current database transaction.
     *
     * @param payment the merchant, the amount, and the terminal and code that make a repeat harmless
     * @param accountId the ledger account that pays
     * @return accepted with the new hold, or refused when too little money is available
     * @throws CodeAlreadyUsedException if the terminal used the code for a different payment
     * @throws IllegalArgumentException if the merchant does not exist or the amount is too large
     */
    CardPaymentResult hold(CardPayment payment, long accountId);

    /**
     * Moves held money to the merchant and closes the hold. Asking again with the same code moves no
     * more money and returns the first answer.
     *
     * @param collection the merchant, its code, the hold and the amount
     * @return accepted with the transaction, or refused when the hold has ended and too little is available
     * @throws CodeAlreadyUsedException if the merchant used the code for a different collection
     * @throws IllegalArgumentException if this merchant has no such hold, or the hold is already collected
     *     or for less money
     */
    CardCollectionResult collect(CardCollection collection);
}
