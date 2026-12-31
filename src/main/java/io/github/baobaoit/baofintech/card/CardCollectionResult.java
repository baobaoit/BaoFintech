package io.github.baobaoit.baofintech.card;

/** The answer to a merchant that collects its money. Both answers are final for the code that was sent. */
sealed interface CardCollectionResult {

    /**
     * The merchant has the money.
     *
     * @param transactionId the transaction that moved it
     */
    record Accepted(long transactionId) implements CardCollectionResult {
    }

    /** The hold had ended, and the customer no longer has enough for the whole amount. */
    record Refused() implements CardCollectionResult {
    }
}
