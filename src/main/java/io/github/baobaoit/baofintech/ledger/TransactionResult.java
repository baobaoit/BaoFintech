package io.github.baobaoit.baofintech.ledger;

/** The answer to a payment or a reversal. Being short of money is normal, so it is a result and not an exception. */
public sealed interface TransactionResult {

    /**
     * The money moved.
     *
     * @param transactionId the id of the new transaction
     */
    record Accepted(long transactionId) implements TransactionResult {
    }

    /** The debited account did not have enough money available, and no money moved. */
    record Refused() implements TransactionResult {
    }
}
