package io.github.baobaoit.baofintech.ledger;

/** The answer to a payment. Being short of money is normal, so it is a result and not an exception. */
public sealed interface PaymentResult {

    /**
     * The money moved.
     *
     * @param transactionId the id of the new transaction
     */
    record Accepted(long transactionId) implements PaymentResult {
    }

    /** The customer did not hold enough money, and nothing was written. */
    record Refused() implements PaymentResult {
    }
}
