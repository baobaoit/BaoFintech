package io.github.baobaoit.baofintech.ledger;

/** The answer to a request to hold money. Being short of money is normal, so it is a result and not an exception. */
public sealed interface HoldResult {

    /**
     * The money is held.
     *
     * @param holdId the id of the new hold
     */
    record Accepted(HoldId holdId) implements HoldResult {
    }

    /** The customer did not have enough money available, and nothing is held. */
    record Refused() implements HoldResult {
    }
}
