package io.github.baobaoit.baofintech.card;

import java.util.Optional;

/** What the card function needs to know about terminals. */
interface Terminals {

    /**
     * Finds the terminal that sent a payment for its own merchant, and keeps it from being blocked or
     * unblocked until the current database transaction ends. Payments of one terminal do not wait for
     * each other.
     *
     * @param asked the payment and its signatures
     * @return the terminal, or empty for every other sender, without the reason
     */
    Optional<Sender> lockSender(SignedPayment asked);

    /**
     * A terminal that has proven who it is.
     *
     * @param blocked whether the bank stopped its new payments
     */
    record Sender(boolean blocked) {
    }
}
