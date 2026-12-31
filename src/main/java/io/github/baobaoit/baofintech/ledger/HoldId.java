package io.github.baobaoit.baofintech.ledger;

/**
 * Names one hold, so that the id of a transaction cannot take its place.
 *
 * @param value the id given by storage
 */
public record HoldId(long value) {

    // Also used for the hold of another merchant, so that nobody can find out what others hold.
    IllegalArgumentException unknown() {
        return new IllegalArgumentException("hold does not exist: " + value);
    }
}
